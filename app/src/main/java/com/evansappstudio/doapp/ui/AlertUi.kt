package com.evansappstudio.doapp.ui

import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.alarm.AlertLevel
import com.evansappstudio.doapp.alarm.AlertPermissions
import com.evansappstudio.doapp.alarm.DoAlarmLog

/**
 * First-time explanation for Loud and Alarm (stored as CRITICAL and PROMINENT).
 * The chosen level is kept even when the system permission is refused.
 */
@Composable
fun rememberAlertChoice(viewModel: ReminderViewModel): (AlertLevel, () -> Unit) -> Unit {
    val context = LocalContext.current
    val askPermissions = rememberPermissionChain()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingApply by androidx.compose.runtime.remember { mutableStateOf<(() -> Unit)?>(null) }
    if (pending != null) {
        val level = AlertLevel.fromName(pending) ?: AlertLevel.STANDARD
        AlertDialog(
            onDismissRequest = {
                pending = null
                pendingApply = null
            },
            title = { Text(alertName(level)) },
            text = {
                Text(
                    if (level == AlertLevel.PROMINENT) {
                        stringResource(R.string.alert_explain_alarm)
                    } else {
                        stringResource(R.string.alert_explain_loud)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.markAlertExplained(level)
                    pendingApply?.invoke()
                    askPermissions(level)
                    pending = null
                    pendingApply = null
                }) { Text(stringResource(R.string.alert_continue)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pending = null
                    pendingApply = null
                }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    return { level, apply ->
        if (level == AlertLevel.STANDARD || viewModel.hasExplainedAlert(level)) {
            apply()
        } else {
            pendingApply = apply
            pending = level.name
        }
    }
}

/** Spec 14 display names. The stored enum names (STANDARD, CRITICAL, PROMINENT) do not change. */
@Composable
fun alertName(level: AlertLevel): String = stringResource(alertNameRes(level))

fun alertNameRes(level: AlertLevel): Int = when (level) {
    AlertLevel.STANDARD -> R.string.level_normal
    AlertLevel.CRITICAL -> R.string.level_loud
    AlertLevel.PROMINENT -> R.string.level_alarm
}

/** Do's one-line explanation under each level (design screen 6). */
@Composable
fun alertLine(level: AlertLevel): String = stringResource(
    when (level) {
        AlertLevel.STANDARD -> R.string.level_normal_line
        AlertLevel.CRITICAL -> R.string.level_loud_line
        AlertLevel.PROMINENT -> R.string.level_alarm_line
    },
)

/** The system permissions a level needs, in the order they are asked for. */
enum class AlertGrant { FULL_SCREEN, DND }

fun neededGrants(level: AlertLevel): List<AlertGrant> = when (level) {
    AlertLevel.PROMINENT -> listOf(AlertGrant.FULL_SCREEN, AlertGrant.DND)
    AlertLevel.CRITICAL -> listOf(AlertGrant.DND)
    AlertLevel.STANDARD -> emptyList()
}

private fun isGranted(context: Context, grant: AlertGrant): Boolean = when (grant) {
    AlertGrant.FULL_SCREEN -> AlertPermissions.canUseFullScreenIntent(context)
    AlertGrant.DND -> AlertPermissions.hasDndAccess(context)
}

/** CONTRACT.md's `needsOnPhone` names for what [level] still lacks on this phone. */
fun missingGrantNames(context: Context, level: AlertLevel): List<String> =
    neededGrants(level).filterNot { isGranted(context, it) }.map {
        when (it) {
            AlertGrant.FULL_SCREEN -> "full_screen"
            AlertGrant.DND -> "dnd"
        }
    }

/** The next missing grant for [level] that has not been asked for yet in this run, or null. */
fun nextGrant(level: AlertLevel, asked: Set<AlertGrant>, granted: (AlertGrant) -> Boolean): AlertGrant? =
    neededGrants(level).firstOrNull { it !in asked && !granted(it) }

/**
 * Opens the system screen for each permission [level] still needs, one after another:
 * when the person comes back from the first, the second opens. Each is asked once per run.
 */
@Composable
fun rememberPermissionChain(): (AlertLevel) -> Unit {
    val context = LocalContext.current
    var chainLevel by rememberSaveable { mutableStateOf<String?>(null) }
    var asked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    fun step() {
        val level = AlertLevel.fromName(chainLevel) ?: return
        val next = nextGrant(level, asked.map { AlertGrant.valueOf(it) }.toSet()) { isGranted(context, it) }
        if (next == null) {
            chainLevel = null
            asked = emptyList()
            return
        }
        asked = asked + next.name
        openGrant(context, next)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && chainLevel != null && asked.isNotEmpty()) step()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return { level ->
        chainLevel = level.name
        asked = emptyList()
        step()
    }
}

private fun openGrant(context: Context, grant: AlertGrant) {
    val intent = when (grant) {
        AlertGrant.FULL_SCREEN -> AlertPermissions.fullScreenSettings(context)
        AlertGrant.DND -> AlertPermissions.dndSettings()
    }
    try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        DoAlarmLog.handlingFailed(id = -1, error)
    }
}

