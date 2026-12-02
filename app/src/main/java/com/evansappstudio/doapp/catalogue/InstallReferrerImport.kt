package com.evansappstudio.doapp.catalogue

// Spec 16: the website's list through the Play install referrer, read once, on first
// launch. No Android imports: the Play client is PlayReferrerSource, behind ReferrerSource.

/** One answer from Play about the install referrer. */
sealed interface ReferrerRead {
    /** Play answered; [referrer] is the install referrer string (null or empty when there was none). */
    data class Ok(val referrer: String?) : ReferrerRead

    /** This Play Store cannot say (FEATURE_NOT_SUPPORTED), or the app was not installed from Play. */
    data object NotSupported : ReferrerRead

    /** Play could not be reached just now (SERVICE_UNAVAILABLE, a disconnect, a timeout). */
    data object TryLater : ReferrerRead
}

fun interface ReferrerSource {
    suspend fun read(): ReferrerRead
}

/** Where the check remembers how far it got (a setting; never in a backup). */
interface ReferrerStateStore {
    fun get(): String?
    fun set(state: String)
}

/**
 * Reads the install referrer once. The first definite answer (a referrer, none, or "not
 * supported") ends it for good; a "try later" is retried on the next launches, up to
 * [MAX_TRIES] in all. Play's documentation asks apps to call it only once after install.
 * Failures are silent: the result is just null.
 */
class InstallReferrerImport(private val store: ReferrerStateStore, private val source: ReferrerSource) {
    /**
     * The list code from the referrer, the first time there is one; null otherwise and ever after.
     * [keep] stores the code before the referrer is marked read, so a list is never lost between
     * the two (QA finding 1). Cancellation (a rotation, the activity closing) passes through and
     * spends no try (QA finding 7).
     */
    suspend fun check(keep: (String) -> Unit = {}): String? {
        val state = store.get()
        if (state == DONE) return null
        val tries = state?.removePrefix(TRYING)?.toIntOrNull() ?: 0
        val read = try {
            source.read()
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (error: Exception) {
            ReferrerRead.TryLater
        }
        return when (read) {
            is ReferrerRead.Ok -> {
                val code = ListLinks.codeFromReferrer(read.referrer)
                if (code != null) keep(code)
                store.set(DONE)
                code
            }
            ReferrerRead.NotSupported -> {
                store.set(DONE)
                null
            }
            ReferrerRead.TryLater -> {
                store.set(if (tries + 1 >= MAX_TRIES) DONE else "$TRYING${tries + 1}")
                null
            }
        }
    }

    companion object {
        const val DONE = "done"
        const val TRYING = "try:"
        const val MAX_TRIES = 3
    }
}
