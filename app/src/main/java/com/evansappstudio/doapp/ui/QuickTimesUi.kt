package com.evansappstudio.doapp.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import java.util.Locale

// Spec 14: the time shortcuts row lives in ReminderForm.kt and their settings in
// SnoozeSettingsScreen.kt (TimeShortcutsScreen). This file keeps the shared clock helpers.

@Composable
fun deviceLocale(): Locale = LocalLocale.current.platformLocale

@Composable
fun rememberIs24Hour(): Boolean {
    val context = LocalContext.current
    var is24Hour by remember { mutableStateOf(DateFormat.is24HourFormat(context)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                is24Hour = DateFormat.is24HourFormat(context)
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.TIME_12_24), false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return is24Hour
}
