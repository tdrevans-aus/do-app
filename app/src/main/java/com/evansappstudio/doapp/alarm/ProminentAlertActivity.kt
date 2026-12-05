package com.evansappstudio.doapp.alarm

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evansappstudio.doapp.ui.DoLook
import com.evansappstudio.doapp.ui.DoLookTheme
import com.evansappstudio.doapp.ui.PhotoThumb
import com.evansappstudio.doapp.DoApp
import com.evansappstudio.doapp.R
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Lock-screen alarm for a reminder at the Alarm level (stored as PROMINENT).
 * Sound is a looping alarm-stream player in this activity, plus FLAG_INSISTENT
 * on the notification when the activity is not in front. No foreground service.
 */
class ProminentAlertActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var stopping = false
    private var unlisten: (() -> Unit)? = null
    private var reminderId: Long = Long.MIN_VALUE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        reminderId = intent.getLongExtra(EXTRA_ID, Long.MIN_VALUE)
        if (reminderId == Long.MIN_VALUE) {
            finish()
            return
        }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val dueAt = intent.getLongExtra(EXTRA_DUE, 0L)
        val app = application as DoApp
        unlisten = AlertSession.listen { id ->
            if (id == reminderId) {
                stopping = true
                finish()
            }
        }
        // The mirror is readable before unlock too.
        val nag = runCatching { app.container.mirror.get(reminderId)?.nagMinutes }.getOrNull() ?: 0
        // Spec 19: the photo file name is in the mirror too; the file itself needs the phone unlocked.
        val photo = runCatching { app.container.mirror.get(reminderId)?.photo }.getOrNull()
        setContent {
            DoLookTheme {
                AlarmScreen(
                    title = title.ifBlank { getString(R.string.app_name) },
                    due = formatDue(dueAt),
                    nagMinutes = nag,
                    photo = photo,
                    onDone = { attend { app.container.commands.markDone(NOTIFICATION, reminderId) } },
                    onSnooze = {
                        attend {
                            app.container.commands.snooze(NOTIFICATION, reminderId, SnoozeDue.TEN_MINUTES_INDEX, SnoozeDue.TEN_MINUTES)
                        }
                    },
                    onStopSound = { attend { app.container.commands.stopAlert(NOTIFICATION, reminderId) } },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (startPlayer()) {
            (application as DoApp).container.notifications.setLoopAudible(reminderId, false)
        }
    }

    override fun onStop() {
        player?.pause()
        if (!stopping && !isFinishing) {
            (application as DoApp).container.notifications.setLoopAudible(reminderId, true)
        }
        super.onStop()
    }

    override fun onDestroy() {
        unlisten?.invoke()
        unlisten = null
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK
        ) {
            attend { (application as DoApp).container.commands.stopAlert(NOTIFICATION, reminderId) }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun attend(block: suspend () -> Unit) {
        stopping = true
        val app = application as DoApp
        app.container.scope.launch { 
            try {
                block()
            } catch (error: Throwable) {
                DoAlarmLog.handlingFailed(reminderId, error)
            }
        }
        finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startPlayer(): Boolean {
        return try {
            val created = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(this@ProminentAlertActivity, Settings.System.DEFAULT_ALARM_ALERT_URI)
                isLooping = true
                prepare()
                start()
            }
            player = created
            true
        } catch (error: Exception) {
            DoAlarmLog.handlingFailed(reminderId, error)
            false
        }
    }

    private fun formatDue(dueAt: Long): String {
        if (dueAt <= 0L) return ""
        return DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(dueAt))
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_DUE = "due"
        private val NOTIFICATION = Origin(Actor.NOTIFICATION)
    }
}

/**
 * Spec 14 full-screen alarm (design screen 9): a big Done, Snooze 10 min, and Stop sound, which
 * stops the ringing but keeps nagging (Scheduler.stopAlert arms the next nag one interval on).
 * Only Done ends a reminder.
 */
@Composable
internal fun AlarmScreen(
    title: String,
    due: String,
    nagMinutes: Int,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onStopSound: () -> Unit,
    /** Spec 19: the reminder's photo file name, or null. Tap it for full size. */
    photo: String? = null,
) {
    Surface(color = DoLook.Ground, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 34.sp, lineHeight = 40.sp),
                color = DoLook.Ink,
                modifier = Modifier.semantics { heading() },
            )
            if (due.isNotEmpty()) Text(text = due, style = MaterialTheme.typography.titleMedium, color = DoLook.Secondary)
            if (nagMinutes > 0) {
                Text(
                    text = stringResource(R.string.alarm_nagging, nagMinutes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DoLook.Alarm,
                )
            }
            PhotoThumb(photo, title, size = 160)
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DoLook.Ink, contentColor = DoLook.Ground),
            ) { Text(stringResource(R.string.action_done), style = MaterialTheme.typography.headlineSmall) }
            OutlinedButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.alarm_snooze_ten), color = DoLook.Ink)
            }
            TextButton(onClick = onStopSound, modifier = Modifier.fillMaxWidth().heightIn(min = DoLook.MinTouch)) {
                Text(stringResource(R.string.action_stop), color = DoLook.Ink)
            }
            Text(
                text = stringResource(R.string.alarm_stop_caption),
                style = MaterialTheme.typography.bodySmall,
                color = DoLook.Secondary,
            )
        }
    }
}
