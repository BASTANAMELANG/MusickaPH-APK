package ph.musicka.app.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import ph.musicka.app.BuildConfig
import java.util.concurrent.TimeUnit

/**
 * Lightweight, non-blocking JSON auto-update checker for MusickaPH.
 *
 * Points to a single [UPDATE_JSON_URL] manifest expecting:
 * ```json
 * {
 *   "versionCode": 2,
 *   "versionName": "1.1.0",
 *   "downloadUrl": "https://.../MusickaPH-1.1.0.apk",
 *   "changelog": "- Bug fixes and improvements",
 *   "forceUpdate": false
 * }
 * ```
 */
object UpdateChecker {

    /** Live raw version.json manifest endpoint on GitHub. */
    const val UPDATE_JSON_URL: String =
        "https://raw.githubusercontent.com/BASTANAMELANG/MusickaPH-APK/main/version.json"

    private const val TIMEOUT_SECONDS = 5L

    @Serializable
    data class RemoteUpdate(
        val versionCode: Int,
        val versionName: String,
        val downloadUrl: String,
        val changelog: String = "",
        val forceUpdate: Boolean = false,
    )

    sealed interface CheckResult {
        data class UpdateAvailable(val update: RemoteUpdate) : CheckResult
        data object UpToDate : CheckResult
        data class Failed(val reason: String) : CheckResult
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_SECONDS + 2L, TimeUnit.SECONDS)
            .build()
    }

    private val _availableUpdate = MutableStateFlow<RemoteUpdate?>(null)
    val availableUpdate = _availableUpdate.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking = _isChecking.asStateFlow()

    @Volatile
    private var startupChecked = false

    /** Fires once asynchronously on startup with graceful offline timeout handling. */
    fun checkOnStartup() {
        if (startupChecked) return
        startupChecked = true
        scope.launch {
            checkNow()
        }
    }

    /** Manually checks [UPDATE_JSON_URL] and compares remote versionCode with [BuildConfig.VERSION_CODE]. */
    suspend fun checkNow(): CheckResult = withContext(Dispatchers.IO) {
        if (_isChecking.value) return@withContext CheckResult.UpToDate
        _isChecking.value = true
        try {
            val request = Request.Builder()
                .url(UPDATE_JSON_URL)
                .header("Accept", "application/json")
                .header("User-Agent", "MusickaPH/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext CheckResult.Failed("HTTP ${response.code}")
                }
                val body = response.body.string()
                val remote = json.decodeFromString(RemoteUpdate.serializer(), body)
                if (remote.versionCode > BuildConfig.VERSION_CODE) {
                    _availableUpdate.value = remote
                    CheckResult.UpdateAvailable(remote)
                } else {
                    _availableUpdate.value = null
                    CheckResult.UpToDate
                }
            }
        } catch (e: Throwable) {
            // Gracefully ignore network/offline failures on startup.
            CheckResult.Failed(e.message ?: "Unable to check for updates")
        } finally {
            _isChecking.value = false
        }
    }

    /** Dismisses an optional update notice for the current session. */
    fun dismissOptionalUpdate() {
        if (_availableUpdate.value?.forceUpdate == true) return
        _availableUpdate.value = null
    }

    /** Opens the APK download URL safely using the system browser / downloader. */
    fun openDownload(context: Context, downloadUrl: String) {
        if (downloadUrl.isBlank()) {
            Toast.makeText(context, "Download URL is unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser or installer found", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(context, "Unable to start update download", Toast.LENGTH_SHORT).show()
        }
    }
}
