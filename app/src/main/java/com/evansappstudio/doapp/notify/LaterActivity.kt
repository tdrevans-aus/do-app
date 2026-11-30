package com.evansappstudio.doapp.notify

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.evansappstudio.doapp.DoApp
import com.evansappstudio.doapp.MainActivity
import com.evansappstudio.doapp.alarm.Actor
import com.evansappstudio.doapp.alarm.DoAlarmLog
import com.evansappstudio.doapp.alarm.Origin
import kotlinx.coroutines.launch

/**
 * Spec 14 QA O4: the notification's Later... lands here first. It shows over the lock screen,
 * so on an Alarm-level reminder it stops the sound at once (Stop sound: the reminder keeps
 * nagging), then hands over to Do, which asks for the unlock and offers the Later choices.
 * No UI of its own.
 */
class LaterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) setShowWhenLocked(true)
        val id = MainActivity.parseLaterId(intent)
        if (id != null) {
            if (intent.getBooleanExtra(EXTRA_STOP_SOUND, false)) {
                val app = application as DoApp
                app.container.scope.launch {
                    try {
                        app.container.commands.stopAlert(Origin(Actor.NOTIFICATION), id)
                    } catch (error: Throwable) {
                        DoAlarmLog.handlingFailed(id, error)
                    }
                }
            }
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setData(intent.data)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_STOP_SOUND = "stop_sound"
    }
}
