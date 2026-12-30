package ph.musicka.app.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import ph.musicka.app.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import ph.musicka.app.data.web.QuietWebChromeClient

private const val MUSIC_ORIGIN = "https://music.youtube.com"

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin" +
        "?ltmpl=music&service=youtube&prompt=select_account" +
    "&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private const val LOAD_TIMEOUT_MS = 20_000L

private const val TAG = "BitChord"

/**
 * In-app Google sign-in for YouTube Music, and the way to change which channel
 * it listens as.
 *
 * [WebSessionMode.SIGN_IN] loads the standard Google web login with
 * `continue=music.youtube.com`. The user authenticates directly against
 * accounts.google.com (2FA, passkeys etc. all work — it's the real page). When
 * Google redirects back to music.youtube.com the listener confirms the profile
 * shown by the live page. This deliberately leaves a multiple-channel account
 * enough time to choose its Personal or Brand identity before anything is
 * saved. The browser's local Google cookies are cleared on the way in without
 * visiting Google's logout endpoint, so adding an account cannot invalidate a
 * previously saved session.
 *
 * [WebSessionMode.SWITCH_CHANNEL] keeps those cookies and opens YouTube Music
 * itself, so the listener can use the avatar menu's own Accounts list — the one
 * screen that authoritatively knows which channels exist and which is which.
 * Nothing is taken automatically there: the session is read when they say so,
 * by raising [captureRequest].
 *
 * Either way what is read is the page's own `ytcfg`, not a guess made later
 * from a server-side fetch. The credential itself never passes through app code.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtMusicLoginScreen(
    mode: WebSessionMode,
    /** Cookie snapshot to install before opening an existing account's channel picker. */
    initialCookie: String? = null,
    onCaptured: (CapturedSession) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Raise to take the session from the page as it stands. Ignored at its
     * initial value, so arriving on the screen doesn't capture anything.
     */
    captureRequest: Int = 0,
    /** Told when a capture was asked for and there was no session to take. */
    onCaptureUnavailable: () -> Unit = {},
    /** True once a signed-in YouTube Music page is available for confirmation. */
    onPageReady: (Boolean) -> Unit = {},
    /** Optional escape hatch when the listener pastes a validated cookie header directly. */
    onManualCookie: ((cookie: String, onResult: (accepted: Boolean, error: String?) -> Unit) -> Unit)? = null,
    /** For a host that needs the WebView set up differently — the TV app, for its remote. */
    configureWebView: (WebView) -> Unit = {},
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var firstRenderDone by remember(mode) { mutableStateOf(false) }
    var loadError by remember(mode) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(mode) { mutableIntStateOf(0) }
    var showPasteCookie by remember(mode) { mutableStateOf(false) }
    var cookieInput by remember(mode) { mutableStateOf("") }
    var cookieError by remember(mode) { mutableStateOf<String?>(null) }
    var submittingCookie by remember(mode) { mutableStateOf(false) }
    val surfaceBackground = MaterialTheme.colorScheme.background
    val surfaceBackgroundArgb = surfaceBackground.toArgb()
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnUnavailable by rememberUpdatedState(onCaptureUnavailable)
    val currentOnPageReady by rememberUpdatedState(onPageReady)
    val currentOnManualCookie by rememberUpdatedState(onManualCookie)

    val retryLoad: () -> Unit = {
        loadError = null
        firstRenderDone = false
        reloadNonce++
        webView?.loadUrl(if (mode == WebSessionMode.SIGN_IN) LOGIN_URL else "$MUSIC_ORIGIN/")
    }

    val clearSessionAndReload: () -> Unit = {
        BrowserSession.clearGoogleCookies()
        CookieManager.getInstance().flush()
        webView?.apply {
            clearCache(true)
            clearHistory()
            clearFormData()
            loadUrl("$MUSIC_ORIGIN/")
        }
        loadError = null
        firstRenderDone = false
        reloadNonce++
        currentOnPageReady(false)
    }

    LaunchedEffect(captureRequest) {
        if (captureRequest == 0) return@LaunchedEffect
        val view = webView
        if (view == null) currentOnUnavailable()
        else captureFrom(view, currentOnCaptured, currentOnUnavailable)
    }

    LaunchedEffect(mode, reloadNonce, firstRenderDone) {
        if (firstRenderDone || loadError != null) return@LaunchedEffect
        delay(LOAD_TIMEOUT_MS)
        if (!firstRenderDone && loadError == null) {
            loadError = "The sign-in page is taking too long to load."
        }
    }

    Column(modifier = modifier.fillMaxSize().background(surfaceBackground)) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    if (mode == WebSessionMode.SIGN_IN) {
                        BrowserSession.clearGoogleCookies()
                    } else initialCookie?.let(BrowserSession::installGoogleCookies)
                    WebView(context).apply {
                        setBackgroundColor(surfaceBackgroundArgb)
                        if (mode == WebSessionMode.SIGN_IN) {
                            clearCache(true)
                            clearHistory()
                            clearFormData()
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        @Suppress("DEPRECATION")
                        settings.databaseEnabled = true
                        settings.userAgentString = browserUserAgent(settings.userAgentString)
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        webChromeClient = QuietWebChromeClient()
                        configureWebView(this)

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loadError = null
                                if (url?.startsWith(MUSIC_ORIGIN) == false) {
                                    currentOnPageReady(false)
                                }
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                firstRenderDone = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                firstRenderDone = true
                                // Reaching the Music origin only enables confirmation.
                                // A multi-channel login can still be waiting for the
                                // listener to choose an identity on this very page.
                                // Capturing automatically here is the race that used to
                                // create a fake "Personal" profile and close too soon.
                                currentOnPageReady(url?.startsWith(MUSIC_ORIGIN) == true)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame != true) return
                                firstRenderDone = true
                                currentOnPageReady(false)
                                loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                    ?: "Could not load the YouTube Music sign-in page."
                            }
                        }

                        webView = this
                        loadUrl(if (mode == WebSessionMode.SIGN_IN) LOGIN_URL else "$MUSIC_ORIGIN/")
                    }
                },
                update = { view ->
                    view.setBackgroundColor(surfaceBackgroundArgb)
                },
            )
            if (!firstRenderDone && loadError == null) {
                Box(
                    modifier = Modifier.fillMaxSize().background(surfaceBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            if (loadError != null && !showPasteCookie) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(surfaceBackground)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Having trouble signing in?",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = loadError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = retryLoad) {
                                Text("Retry")
                            }
                            OutlinedButton(onClick = clearSessionAndReload) {
                                Text("Clear session")
                            }
                        }
                        if (currentOnManualCookie != null) {
                            TextButton(onClick = {
                                cookieError = null
                                showPasteCookie = true
                            }) {
                                Text("Paste cookie / token")
                            }
                        }
                    }
                }
            }
            if (showPasteCookie) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(surfaceBackground)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Paste cookie / token",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Paste your Cookie header from music.youtube.com. It must include SAPISID or __Secure-3PAPISID.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = cookieInput,
                                onValueChange = {
                                    cookieInput = it
                                    if (cookieError != null) cookieError = null
                                },
                                label = { Text("YouTube Music cookie header") },
                                isError = cookieError != null,
                                supportingText = cookieError?.let { msg -> { Text(msg) } },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        showPasteCookie = false
                                        cookieError = null
                                    },
                                    enabled = !submittingCookie,
                                ) {
                                    Text("Cancel")
                                }
                                Button(
                                    enabled = !submittingCookie && cookieInput.isNotBlank(),
                                    onClick = {
                                        val trimmed = cookieInput.trim()
                                        if (!AuthStore.hasApiSid(trimmed)) {
                                            cookieError = "Missing required cookies (SAPISID or __Secure-3PAPISID)."
                                            return@Button
                                        }
                                        val handler = currentOnManualCookie ?: return@Button
                                        submittingCookie = true
                                        cookieError = null
                                        handler(trimmed) { accepted, error ->
                                            submittingCookie = false
                                            if (accepted) {
                                                cookieInput = ""
                                                showPasteCookie = false
                                            } else {
                                                cookieError = error ?: "Could not verify that YouTube Music session."
                                            }
                                        }
                                    },
                                ) {
                                    Text(if (submittingCookie) "Checking…" else "Save")
                                }
                            }
                        }
                    }
                }
            }
        }
        if (currentOnManualCookie != null && !showPasteCookie && loadError == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = clearSessionAndReload) {
                    Text("Clear session")
                }
                TextButton(onClick = {
                    cookieError = null
                    showPasteCookie = true
                }) {
                    Text("Paste cookie / token")
                }
            }
        }
    }
}

/**
 * Takes the session from [view], if it is holding one.
 *
 * @return whether there was one to take. False means the cookie jar has no
 *   signing secret in it yet — the page is mid-login, or is not a YouTube page
 *   at all — and the caller should leave the screen open rather than saving
 *   something that cannot sign a request. See [AuthStore.hasApiSid].
 */
private fun captureFrom(
    view: WebView,
    onCaptured: (CapturedSession) -> Unit,
    onUnavailable: () -> Unit,
) {
    val cookies = CookieManager.getInstance().getCookie(MUSIC_ORIGIN)
    if (cookies == null || !AuthStore.hasApiSid(cookies)) {
        onUnavailable()
        return
    }
    // Flushed here rather than left to the WebView's own schedule: the screen
    // is usually closing in the next frame, and a cookie jar written after
    // that is a jar the next sign-in reads instead of this one.
    CookieManager.getInstance().flush()

    view.evaluateJavascript(YTCFG_PROBE) { raw ->
        val config = raw.parseConfig()
        val loggedIn = config?.get("loggedIn").let {
            it is JsonPrimitive && it.content == "true"
        }
        if (config == null || !loggedIn) {
            Log.w(TAG, "confirmation requested before the page exposed a signed-in identity")
            onUnavailable()
            return@evaluateJavascript
        }
        val pageId = config.string("pageId")
        onCaptured(
            CapturedSession(
                cookie = cookies,
                // A delegated identity is the most specific answer the live
                // page can give. Otherwise normalise its DATASYNC_ID.
                dataSyncId = pageId ?: normalizeDataSyncId(config.string("dataSyncId")),
                pageId = pageId,
                authUser = config.string("authUser"),
                visitorData = config.string("visitorData"),
                clientVersion = config.string("clientVersion"),
                loggedIn = true,
            ),
        )
    }
}

/**
 * The identity of the page as the page itself has it.
 *
 * Returns an object rather than a string so the WebView serialises it — a
 * probe that stringified its own result would come back double-encoded. A page
 * without `ytcfg` (an error page, a redirect that hasn't landed) returns null,
 * which is a fine answer and not an error.
 */
private const val YTCFG_PROBE = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var get = function (key) {
      var value = window.ytcfg.get(key);
      return (value === undefined || value === null || value === '') ? null : String(value);
    };
    return {
      loggedIn: String(!!window.ytcfg.get('LOGGED_IN')),
      pageId: get('DELEGATED_SESSION_ID'),
      dataSyncId: get('DATASYNC_ID'),
      authUser: get('SESSION_INDEX'),
      visitorData: get('VISITOR_DATA'),
      clientVersion: get('INNERTUBE_CLIENT_VERSION')
    };
  } catch (e) {
    return null;
  }
})()
"""

private val json = Json { ignoreUnknownKeys = true }

/** The probe's result, or null for anything that isn't the object it promises. */
private fun String?.parseConfig(): JsonObject? =
    this?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
