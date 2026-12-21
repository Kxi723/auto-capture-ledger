package com.itskxi.money.data.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Result of asking Google for access to the owner's Drive. */
sealed interface DriveAccess {
    /** Access granted; [token] is a short-lived OAuth access token for the Drive REST API. */
    data class Granted(val token: String) : DriveAccess

    /** The owner must approve first: launch [intent] (an IntentSender) from an activity. */
    data class NeedsConsent(val intent: PendingIntent) : DriveAccess

    /** Google Play services refused or is unavailable; [message] says why. */
    data class Failed(val message: String) : DriveAccess
}

/** Gets Drive access tokens for the owner's Google account. Fake it in tests. */
interface DriveAuth {
    /**
     * Asks for access. When the owner approved before, this returns [DriveAccess.Granted]
     * without any screen, so the daily background backup can use it too.
     */
    suspend fun authorize(): DriveAccess

    /** Reads the outcome of the consent screen launched from [DriveAccess.NeedsConsent]. */
    fun resultOf(data: Intent?): DriveAccess
}

/**
 * [DriveAuth] through Google Identity Services. Only the `drive.file` scope is requested: the app
 * can see and change the files it created itself (the backups), and nothing else in the
 * owner's Drive. The Google Cloud OAuth client is matched by package name and signing key, so no
 * client id or secret lives in the app (see docs/BACKUP_SETUP.md).
 */
class GoogleDriveAuth(context: Context) : DriveAuth {
    private val client = Identity.getAuthorizationClient(context.applicationContext)
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
        .build()

    override suspend fun authorize(): DriveAccess = try {
        toAccess(client.authorize(request).await())
    } catch (e: ApiException) {
        DriveAccess.Failed("Google sign-in failed (code ${e.statusCode})")
    }

    override fun resultOf(data: Intent?): DriveAccess = try {
        toAccess(client.getAuthorizationResultFromIntent(data))
    } catch (e: ApiException) {
        DriveAccess.Failed("Google sign-in was cancelled or failed (code ${e.statusCode})")
    }

    private fun toAccess(result: AuthorizationResult): DriveAccess {
        val pending = result.pendingIntent
        val token = result.accessToken
        return when {
            result.hasResolution() && pending != null -> DriveAccess.NeedsConsent(pending)
            token != null -> DriveAccess.Granted(token)
            else -> DriveAccess.Failed("Google did not return access to Drive")
        }
    }

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
