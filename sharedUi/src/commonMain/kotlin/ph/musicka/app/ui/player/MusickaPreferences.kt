package ph.musicka.app.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Visual presentation modes for the Now Playing screen. */
enum class NowPlayingViewMode(val label: String) {
    DEFAULT("Default"),
    VINYL("Vinyl"),
    POSTER("Poster"),
}

/**
 * Shared UI & content preferences for MusickaPH accessed from both the Android
 * app module (Settings) and shared Compose player UI (Now Playing).
 */
object MusickaPreferences {
    private val _viewMode = MutableStateFlow(NowPlayingViewMode.DEFAULT)
    val viewMode = _viewMode.asStateFlow()

    private val _vinylMode = MutableStateFlow(false)
    /** Convenience mirror: true when [viewMode] is [NowPlayingViewMode.VINYL]. */
    val vinylMode = _vinylMode.asStateFlow()

    private val _amoledBlack = MutableStateFlow(false)
    /** Pure black (#000000) background override for OLED screens. */
    val amoledBlack = _amoledBlack.asStateFlow()

    private val _contentRegion = MutableStateFlow("PH")
    /** Region override for Home/Charts/Search feeds: "AUTO", "PH", "US", or "GLOBAL". */
    val contentRegion = _contentRegion.asStateFlow()

    @Volatile
    private var onViewModeChanged: ((NowPlayingViewMode) -> Unit)? = null

    @Volatile
    private var onAmoledBlackChanged: ((Boolean) -> Unit)? = null

    @Volatile
    private var onContentRegionChanged: ((String) -> Unit)? = null

    fun install(
        initialViewMode: NowPlayingViewMode = NowPlayingViewMode.DEFAULT,
        persistViewMode: (NowPlayingViewMode) -> Unit = {},
        initialAmoledBlack: Boolean = false,
        persistAmoledBlack: (Boolean) -> Unit = {},
        initialContentRegion: String = "PH",
        persistContentRegion: (String) -> Unit = {},
    ) {
        _viewMode.value = initialViewMode
        _vinylMode.value = initialViewMode == NowPlayingViewMode.VINYL
        onViewModeChanged = persistViewMode
        _amoledBlack.value = initialAmoledBlack
        onAmoledBlackChanged = persistAmoledBlack
        _contentRegion.value = initialContentRegion
        onContentRegionChanged = persistContentRegion
    }

    fun setViewMode(mode: NowPlayingViewMode) {
        _viewMode.value = mode
        _vinylMode.value = mode == NowPlayingViewMode.VINYL
        onViewModeChanged?.invoke(mode)
    }

    fun setVinylMode(enabled: Boolean) {
        setViewMode(if (enabled) NowPlayingViewMode.VINYL else NowPlayingViewMode.DEFAULT)
    }

    fun toggleVinylMode() {
        setVinylMode(_viewMode.value != NowPlayingViewMode.VINYL)
    }

    fun setAmoledBlack(enabled: Boolean) {
        _amoledBlack.value = enabled
        onAmoledBlackChanged?.invoke(enabled)
    }

    fun setContentRegion(region: String) {
        val normalized = region.trim().uppercase().ifEmpty { "PH" }
        _contentRegion.value = normalized
        onContentRegionChanged?.invoke(normalized)
    }
}
