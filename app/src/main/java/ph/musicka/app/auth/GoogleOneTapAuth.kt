package ph.musicka.app.auth

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import ph.musicka.app.data.DebugLog as Log

sealed interface AuthOutcome {
    data class Success(val credential: GoogleIdTokenCredential) : AuthOutcome
    object UserCancelled : AuthOutcome
    data class ConfigurationMissing(val message: String) : AuthOutcome
    data class Error(val message: String) : AuthOutcome
}

/**
 * Native in-app Google 1-Tap sign-in and credential manager integration.
 * Keeps authentication inside MusickaPH without external Chrome/browser redirects.
 */
object GoogleOneTapAuth {

    /**
     * Triggers the native Android CredentialManager 1-Tap Google Account picker bottom sheet.
     * Differentiates explicit outcomes (Success, UserCancelled, ConfigurationMissing, Error).
     */
    suspend fun authenticateNative(
        context: Context,
        webClientId: String = ph.musicka.app.BuildConfig.GOOGLE_WEB_CLIENT_ID,
    ): AuthOutcome {
        if (webClientId.isBlank()) {
            val msg = "Google Sign-In configuration missing: GOOGLE_WEB_CLIENT_ID is not set in local.properties."
            Log.w("GoogleOneTapAuth", msg)
            return AuthOutcome.ConfigurationMissing(msg)
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val result = credentialManager.getCredential(context = context, request = request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                AuthOutcome.Success(GoogleIdTokenCredential.createFrom(credential.data))
            } else {
                val msg = "CredentialManager returned unexpected credential type: ${credential.type}"
                Log.w("GoogleOneTapAuth", msg)
                AuthOutcome.Error(msg)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.d("GoogleOneTapAuth", "User cancelled 1-Tap account picker.")
            AuthOutcome.UserCancelled
        } catch (e: Exception) {
            val msg = "CredentialManager 1-Tap failed [${e.javaClass.name}]: ${e.message}"
            Log.e("GoogleOneTapAuth", msg, e)
            AuthOutcome.Error(msg)
        }
    }

    /**
     * Legacy wrapper for backward compatibility.
     */
    suspend fun getGoogleIdToken(
        context: Context,
        webClientId: String = ph.musicka.app.BuildConfig.GOOGLE_WEB_CLIENT_ID,
    ): GoogleIdTokenCredential? {
        return when (val outcome = authenticateNative(context, webClientId)) {
            is AuthOutcome.Success -> outcome.credential
            else -> null
        }
    }

    /**
     * Clears credential state on sign-out so Android does not auto-select the previous account.
     */
    suspend fun clearCredentialState(context: Context) {
        try {
            val credentialManager = CredentialManager.create(context)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("GoogleOneTapAuth", "Failed to clear credential state: ${e.message}")
        }
    }
}
