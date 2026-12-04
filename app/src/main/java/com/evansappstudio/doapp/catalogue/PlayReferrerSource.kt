package com.evansappstudio.doapp.catalogue

import android.content.Context
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerClient.InstallReferrerResponse
import com.android.installreferrer.api.InstallReferrerStateListener
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Spec 16: the Google Play Install Referrer library (com.android.installreferrer, 2.2):
 * newBuilder, startConnection, onInstallReferrerSetupFinished, getInstallReferrer, then
 * endConnection, as Play's documentation describes. Any failure is "try later" or "not
 * supported"; nothing is shown to the person.
 */
class PlayReferrerSource(context: Context, private val timeoutMs: Long = 10_000) : ReferrerSource {
    private val appContext = context.applicationContext

    override suspend fun read(): ReferrerRead = withTimeoutOrNull(timeoutMs) {
        val client = InstallReferrerClient.newBuilder(appContext).build()
        try {
            suspendCancellableCoroutine<ReferrerRead> { continuation ->
                client.startConnection(object : InstallReferrerStateListener {
                    override fun onInstallReferrerSetupFinished(responseCode: Int) {
                        val result: ReferrerRead = when (responseCode) {
                            InstallReferrerResponse.OK -> try {
                                ReferrerRead.Ok(client.installReferrer.installReferrer)
                            } catch (error: Exception) {
                                ReferrerRead.TryLater
                            }
                            InstallReferrerResponse.FEATURE_NOT_SUPPORTED,
                            InstallReferrerResponse.DEVELOPER_ERROR,
                            InstallReferrerResponse.PERMISSION_ERROR,
                            -> ReferrerRead.NotSupported
                            else -> ReferrerRead.TryLater
                        }
                        if (continuation.isActive) continuation.resume(result)
                    }

                    override fun onInstallReferrerServiceDisconnected() {
                        if (continuation.isActive) continuation.resume(ReferrerRead.TryLater)
                    }
                })
            }
        } catch (error: kotlin.coroutines.cancellation.CancellationException) {
            throw error
        } catch (error: Exception) {
            // startConnection throws when there is no Play Store at all (sideloaded test phones).
            ReferrerRead.NotSupported
        } finally {
            try {
                client.endConnection()
            } catch (error: Exception) {
                // Already closed.
            }
        }
    } ?: ReferrerRead.TryLater
}
