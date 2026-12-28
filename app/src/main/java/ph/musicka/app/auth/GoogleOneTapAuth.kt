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

/**
 * Native in-app Google 1-Tap sign-in and credential manager integration.
 * Keeps authentication inside MusickaPH without external Chrome/browser redirects.
 */
object GoogleOneTapAuth {

    /**
     * Triggers the native Android CredentialManager 1-Tap Google Account picker bottom sheet.
     * Returns the [GoogleIdTokenCredential] if selected, or null if cancelled or unavailable.
     */
    suspend fun getGoogleIdToken(context: Context, webClientId: String): GoogleIdTokenCredential? {
        if (webClientId.isBlank()) {
            Log.w("GoogleOneTapAuth", "CredentialManager 1-Tap failed: missing serverClientId (Web Client ID is blank).")
            return null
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
                GoogleIdTokenCredential.createFrom(credential.data)
            } else {
                Log.w("GoogleOneTapAuth", "CredentialManager 1-Tap returned unexpected credential type: ${credential.type}")
                null
            }
        } catch (e: GetCredentialCancellationException) {
            Log.d("GoogleOneTapAuth", "User cancelled 1-Tap account picker.")
            null
        } catch (e: Exception) {
            Log.e("GoogleOneTapAuth", "CredentialManager 1-Tap failed [${e.javaClass.name}]: ${e.message}", e)
            null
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
