package com.evansappstudio.doapp.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

// Spec 16: voice add through the phone's own speech recogniser. Do never holds the microphone
// (no RECORD_AUDIO): the system app does, and hands back text that goes into the Add field as
// if typed, so the parse preview, tidy title and Undo all apply. Nothing is saved automatically.

/** Starts speech input; [available] is false when no recogniser activity is installed. */
interface SpeechInput {
    val available: Boolean
    fun listen()
}

object Speech {
    /**
     * `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, free-form, the device language. Results come
     * back through an activity result (the docs: startActivity alone is not supported).
     * EXTRA_PREFER_OFFLINE is not set: on Android it means "only offline", which fails on
     * phones without an offline model; the recogniser already uses one when it has it.
     */
    fun intent(prompt: String?, locale: Locale = Locale.getDefault()): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .apply { if (prompt != null) putExtra(RecognizerIntent.EXTRA_PROMPT, prompt) }

    /** True when some activity handles the intent (the manifest's <queries> makes it visible on Android 11+). */
    fun available(context: Context): Boolean =
        context.packageManager.queryIntentActivities(intent(null), PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()

    /** The best result, trimmed; null on cancel or nothing heard. */
    fun text(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK) return null
        return data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * The system recogniser, launched for a result. The text goes to [onText] as it stands when
 * the result arrives, so a rotation while the recogniser is open still fills the field.
 */
@Composable
fun rememberSpeechInput(prompt: String?, onText: (String) -> Unit): SpeechInput {
    val context = LocalContext.current
    val available = remember(context) { Speech.available(context) }
    val currentOnText by rememberUpdatedState(onText)
    val currentPrompt by rememberUpdatedState(prompt)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Speech.text(result.resultCode, result.data)?.let { currentOnText(it) }
    }
    return remember(available, launcher) {
        object : SpeechInput {
            override val available: Boolean = available

            override fun listen() {
                try {
                    launcher.launch(Speech.intent(currentPrompt))
                } catch (error: android.content.ActivityNotFoundException) {
                    // The recogniser went away since the check; the button just does nothing.
                }
            }
        }
    }
}
