package ph.musicka.app.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared UI & content preferences for MusickaPH accessed from both the Android
 * app module (Settings) and shared Compose player UI (Now Playing).
 */
object MusickaPreferences {
    private val _vinylMode = MutableStateFlow(false)
    /** False = Spotify-style Cover Art (default). True = Spinning Vinyl disc on Now Playing. */
    val vinylMode = _vinylMode.asStateFlow()

    private val _contentRegion = MutableStateFlow("PH")
    /** Region override for Home/Charts/Search feeds: "AUTO", "PH", "US", or "GLOBAL". */
    val contentRegion = _contentRegion.asStateFlow()

    @Volatile
    private var onVinylModeChanged: ((Boolean) -> Unit)? = null

    @Volatile
    private var onContentRegionChanged: ((String) -> Unit)? = null

    fun install(
        initialVinylMode: Boolean,
        persistVinylMode: (Boolean) -> Unit,
        initialContentRegion: String = "PH",
        persistContentRegion: (String) -> Unit = {},
    ) {
        _vinylMode.value = initialVinylMode
        onVinylModeChanged = persistVinylMode
        _contentRegion.value = initialContentRegion
        onContentRegionChanged = persistContentRegion
    }

    fun setVinylMode(enabled: Boolean) {
        _vinylMode.value = enabled
        onVinylModeChanged?.invoke(enabled)
    }

    fun toggleVinylMode() {
        setVinylMode(!_vinylMode.value)
    }

    fun setContentRegion(region: String) {
        val normalized = region.trim().uppercase().ifEmpty { "PH" }
        _contentRegion.value = normalized
        onContentRegionChanged?.invoke(normalized)
    }
}
