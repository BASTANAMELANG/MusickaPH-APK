package ph.musicka.app.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.BitmapImage
import coil3.Image as CoilImage
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.memory.MemoryCache
import coil3.request.SuccessResult
import ph.musicka.app.data.model.QueueEntryIdentity
import ph.musicka.app.data.model.Song
import ph.musicka.app.playback.AutoMixArtworkTuning
import ph.musicka.app.playback.AutoMixVisualPhase
import ph.musicka.app.playback.AutoMixVisualState

/** Hold pixels and hold-over key without retaining a request's platform context. */
internal class DecodedAutoMixCover(
    val image: CoilImage,
    val cacheKey: MemoryCache.Key?,
    val painter: Painter? = null,
)

internal fun SuccessResult.decodedAutoMixCover(painter: Painter? = null): DecodedAutoMixCover? {
    val bitmap = image as? BitmapImage ?: return null
    return DecodedAutoMixCover(bitmap, memoryCacheKey, painter)
}

/** The actual Phase 1 results, retained separately by surface size. Main only. */
internal object AutoMixPreparedCover {
    private var latest: Pair<Long, DecodedAutoMixCover>? = null
    private var latestMini: Pair<Long, DecodedAutoMixCover>? = null

    fun retain(generation: Long, result: SuccessResult) {
        latest = result.decodedAutoMixCover()?.let { generation to it }
    }

    fun forGeneration(generation: Long): DecodedAutoMixCover? =
        latest?.takeIf { it.first == generation }?.second

    fun retainMini(generation: Long, result: SuccessResult) {
        latestMini = result.decodedAutoMixCover()?.let { generation to it }
    }

    fun miniForGeneration(generation: Long): DecodedAutoMixCover? =
        latestMini?.takeIf { it.first == generation }?.second
}

internal fun coverOccurrence(song: Song, queue: List<Song>, index: Int): QueueEntryIdentity? {
    val current = queue.getOrNull(index) ?: return null
    if (current.videoId != song.videoId || current.queueEntryId != song.queueEntryId) return null
    val ordinal = (0 until index).count {
        queue[it].videoId == song.videoId && queue[it].queueEntryId == song.queueEntryId
    }
    return QueueEntryIdentity(song.videoId, song.queueEntryId, ordinal)
}

internal class AutoMixCoverState(
    private val miniOutgoing: ((AutoMixVisualState) -> DecodedAutoMixCover?)? = null,
    private val preparedIncoming: (Long) -> DecodedAutoMixCover? = if (miniOutgoing == null) {
        AutoMixPreparedCover::forGeneration
    } else AutoMixPreparedCover::miniForGeneration,
) {
    private class PairFrames(
        val generation: Long,
        val outgoing: QueueEntryIdentity,
        val incoming: QueueEntryIdentity,
        val frames: AutoMixCoverFrames,
    )

    private var current: QueueEntryIdentity? = null
    private var currentArt: PlayerArtwork? = null
    private var armedArt: PlayerArtwork? = null
    private var armedCover: DecodedAutoMixCover? = null
    private var armedGeneration: Long? = null
    private var seenMix: Long? = null
    private var frozen: PairFrames? = null
    private var active by mutableStateOf<PairFrames?>(null)
    private var promoted by mutableStateOf<Pair<QueueEntryIdentity, AutoMixCoverFrames>?>(null)
    private var progress by mutableFloatStateOf(0f)
    private var latest: AutoMixVisualState? = null

    fun bind(occurrence: QueueEntryIdentity?, art: PlayerArtwork?, visual: AutoMixVisualState?) {
        if (current != occurrence) {
            // Session metadata can move before the collector consumes the mix.
            // Retain this exact outgoing occurrence, not a general previous track.
            if (visual?.mixActive == true && visual.outgoing.identity == current && visual.incoming.identity == occurrence &&
                seenMix != visual.generation
            ) {
                armedGeneration = visual.generation
                armedArt = currentArt
                armedCover = promoted?.takeIf { it.first == current }?.second?.base
            }
            if (promoted?.first == current) promoted = null
        }
        current = occurrence
        currentArt = art
        if (visual?.phase == AutoMixVisualPhase.ARMED && visual.outgoing.identity == current) {
            armedGeneration = visual.generation
            armedArt = art
            armedCover = promoted?.takeIf { it.first == current }?.second?.base
        }
    }

    fun update(visual: AutoMixVisualState?, gate: AutoMixArtworkGate = AutoMixArtworkGate()) {
        latest = visual
        if (visual == null || visual.phase == AutoMixVisualPhase.CANCELLED || !gate.allows(visual.generation)) {
            if (visual != null) seenMix = visual.generation
            val pair = active
            // If the session already owns a decoded member of the pair, snap to it
            // without a Coil arrival fade. A new occurrence ignores this single frame.
            if (pair != null && visual?.generation == pair.generation) {
                val selection = current
                if (selection != null) pair.selectedFrames(selection)?.let { promoted = selection to it }
            }
            active = null
            frozen = null
            armedArt = null
            armedCover = null
            armedGeneration = null
            return
        }
        when (visual.phase) {
            AutoMixVisualPhase.ARMED -> {
                active = null
                frozen = null
                armedGeneration = visual.generation
                armedArt = currentArt.takeIf { visual.outgoing.identity == current }
                armedCover = promoted?.takeIf { it.first == visual.outgoing.identity }?.second?.base
            }
            AutoMixVisualPhase.MIXING -> {
                if (seenMix != visual.generation) {
                    // Choose once from pixels prepared before the overlap. Do not change
                    // the layer stack if a decode finishes after this generation starts.
                    seenMix = visual.generation
                    val outgoing = promoted?.takeIf { it.first == visual.outgoing.identity }?.second?.base
                        ?: armedCover.takeIf { armedGeneration == visual.generation }
                        ?: miniOutgoing?.invoke(visual)
                        ?: (armedArt.takeIf { armedGeneration == visual.generation }
                            ?: currentArt.takeIf { visual.outgoing.identity == current })
                            ?.decodedCoverBefore(visual.generation)
                    val incoming = preparedIncoming(visual.generation)
                    frozen = if (outgoing != null && incoming != null && visual.artworkProgress < 1f) {
                        PairFrames(
                            visual.generation, visual.outgoing.identity, visual.incoming.identity,
                            AutoMixCoverFrames(outgoing, incoming, visual.generation) {
                                AutoMixRevealClock.progress(latest?.takeIf { it.generation == visual.generation }, progress)
                            },
                        )
                    } else null
                    armedArt = null
                    armedCover = null
                }
                if (visual.swapSeconds != null && visual.artworkWindow == null) frozen = null
                val pair = frozen
                progress = visual.artworkProgress
                if (pair != null && visual.artworkWindow != null && visual.artworkProgress >= 1f) {
                    promote(pair)
                } else {
                    // The session may publish its new item before the clock sample
                    // for the swap. Keep the outgoing pixels pinned at zero through it.
                    active = pair
                }
            }
            AutoMixVisualPhase.COMPLETED -> {
                seenMix = visual.generation
                // Completion may be conflated with the final progress tick.
                frozen?.takeIf { it.generation == visual.generation && visual.artworkWindow != null }
                    ?.let(::promote)
                active = null
                frozen = null
                armedArt = null
                armedCover = null
            }
            AutoMixVisualPhase.CANCELLED -> Unit // handled above
        }
    }

    private fun promote(pair: PairFrames) {
        val incoming = pair.frames.incoming ?: return
        promoted = pair.incoming to AutoMixCoverFrames(incoming)
        active = null
        frozen = null
    }

    private fun PairFrames.selectedFrames(occurrence: QueueEntryIdentity?): AutoMixCoverFrames? =
        when (occurrence) {
            outgoing -> AutoMixCoverFrames(frames.base)
            incoming -> frames.incoming?.let { AutoMixCoverFrames(it) }
            else -> null
        }

    fun framesFor(occurrence: QueueEntryIdentity?, gate: AutoMixArtworkGate = AutoMixArtworkGate()): AutoMixCoverFrames? {
        val pair = active
        if (pair != null && (occurrence == pair.outgoing || occurrence == pair.incoming)) {
            return if (gate.allows(pair.generation)) pair.frames else pair.selectedFrames(occurrence)
        }
        return promoted?.takeIf { it.first == occurrence }?.second
    }

    fun promotedFor(occurrence: QueueEntryIdentity?): DecodedAutoMixCover? =
        promoted?.takeIf { it.first == occurrence }?.second?.base
}

@Composable
internal fun rememberAutoMixCover(
    occurrence: QueueEntryIdentity?,
    art: PlayerArtwork,
    gate: AutoMixArtworkGate,
): AutoMixCoverState {
    val feed = PlayerPlatform.host.autoMixVisualState
    val cover = remember(feed) { AutoMixCoverState() }
    SideEffect {
        cover.bind(occurrence, art, feed?.value?.takeIf { gate.allows(it.generation) })
        cover.promotedFor(occurrence)?.let(art::noteDisplayedCover)
    }
    LaunchedEffect(feed, cover, gate) { feed?.collect { cover.update(it, gate) } }
    AutoMixRevealClockEffect()
    return cover
}

private class DisplayedMiniCovers {
    private class Frame(
        val occurrence: QueueEntryIdentity,
        val cover: DecodedAutoMixCover,
        val decodedDuring: Long?,
    )

    private var latest: Frame? = null
    private var previous: Frame? = null

    fun before(visual: AutoMixVisualState): DecodedAutoMixCover? =
        latest.eligibleFor(visual)
            // The new row may report a success before the collector sees the mix.
            ?: previous.eligibleFor(visual).takeIf { latest?.decodedDuring == visual.generation }

    private fun Frame?.eligibleFor(visual: AutoMixVisualState): DecodedAutoMixCover? =
        this?.takeIf { it.occurrence == visual.outgoing.identity && it.decodedDuring != visual.generation }?.cover

    fun rememberSuccess(occurrence: QueueEntryIdentity, state: AsyncImagePainter.State.Success, visual: AutoMixVisualState?) {
        // Coil's success painter is the decoded endpoint, not its arrival crossfade.
        val cover = state.result.decodedAutoMixCover(state.painter) ?: return
        val active = visual?.takeIf { it.mixActive }
        if (active != null && active.outgoing.identity == occurrence && before(active) != null) return
        if (latest?.occurrence != occurrence) previous = latest
        latest = Frame(occurrence, cover, active?.generation)
    }
}

/** Own once above the mini layouts; invoke the returned artwork slot inside their existing frames. */
@Composable
fun rememberMiniAutoMixArtwork(
    song: Song?,
    queue: List<Song>,
    index: Int,
): @Composable (String?, Modifier) -> Unit {
    val occurrence = remember(song?.videoId, song?.queueEntryId, queue, index) {
        song?.let { coverOccurrence(it, queue, index) }
    }
    val feed = PlayerPlatform.host.autoMixVisualState
    val displayed = remember(feed) { DisplayedMiniCovers() }
    val cover = remember(feed) { AutoMixCoverState(displayed::before) }
    val gate = autoMixArtworkGate(mini = true)
    SideEffect { cover.bind(occurrence, null, feed?.value?.takeIf { gate.allows(it.generation) }) }
    LaunchedEffect(feed, cover, gate) { feed?.collect { cover.update(it, gate) } }
    AutoMixRevealClockEffect()

    return { model, modifier ->
        AutoMixCover(cover.framesFor(occurrence, gate), modifier, blur = false) { artworkModifier ->
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { state ->
                    if (occurrence != null && state.result.request.data == model) {
                        displayed.rememberSuccess(occurrence, state, feed?.value)
                    }
                },
                modifier = artworkModifier,
            )
        }
    }
}

internal class AutoMixCoverFrames(
    val base: DecodedAutoMixCover,
    val incoming: DecodedAutoMixCover? = null,
    val generation: Long = 0L,
    val progress: () -> Float = { 0f },
)

/** The frame, clip, shadow and any still/video masks belong to the caller. */
@Composable
internal fun AutoMixCover(
    frames: AutoMixCoverFrames?,
    modifier: Modifier,
    blur: Boolean,
    fallback: @Composable (Modifier) -> Unit,
) {
    if (frames == null) {
        fallback(modifier)
        return
    }
    val base = frames.base
    val incoming = frames.incoming
    Box(modifier) {
        if (incoming == null) {
            DecodedCover(base, Modifier.fillMaxSize())
        } else {
            val eased = { AutoMixArtworkTuning.revealProgress(frames.progress()) }
            DecodedCover(base, Modifier.fillMaxSize())
            AutoMixIncomingStill(incoming, eased, frames.generation, blur = blur)
        }
    }
}

/** Only the incoming still is isolated by the effect, never the outgoing Canvas. */
@Composable
internal fun AutoMixIncomingStill(
    result: DecodedAutoMixCover,
    eased: () -> Float,
    generation: Long,
    polish: Boolean = true,
    blur: Boolean = true,
) {
    DecodedCover(result, Modifier.fillMaxSize().then(autoMixIncomingMask(eased, generation, polish, blur)))
}

@Composable
private fun autoMixIncomingMask(eased: () -> Float, generation: Long, polish: Boolean, blur: Boolean): Modifier {
    val appReduced = PlayerSettings.reduceAnimation.collectAsState()
    val systemMotion = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val reducedMotion = { appReduced.value || systemMotion?.scaleFactor == 0f }
    return if (polish) PlayerPlatform.host.autoMixIncomingReveal(eased, reducedMotion, generation, blur)
    else Modifier.graphicsLayer { alpha = eased() }
}

/** The sleeve measures and clips both pictures, then feathers the composite once. */
@Composable
internal fun AutoMixGestureCover(
    art: PlayerArtwork,
    frames: AutoMixCoverFrames?,
    pair: AutoMixCanvasTracks,
    outgoing: () -> ImageBitmap?,
) {
    val matching = frames?.takeIf { it.generation == pair.generation }
    Box(Modifier.fillMaxSize()) {
        AutoMixPlayerCover(art, matching?.let { AutoMixCoverFrames(it.base) }, Modifier.fillMaxSize())
        outgoing()?.let {
            Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        val incoming = pair.gestureIncoming?.takeIf { pair.liveIncoming && !pair.sharesClip }?.image
        if (incoming != null) {
            val mask = autoMixIncomingMask(pair::reveal, pair.generation, polish = true, blur = true)
            Image(incoming, contentDescription = null, modifier = Modifier.fillMaxSize().then(mask), contentScale = ContentScale.Crop)
        } else if (!pair.sharesClip) {
            matching?.incoming?.let { AutoMixIncomingStill(it, pair::reveal, pair.generation) }
        }
    }
}

@Composable
internal fun DecodedCover(result: DecodedAutoMixCover, modifier: Modifier) {
    val context = LocalPlatformContext.current
    val painter = result.painter ?: remember(result.image, context) { result.image.asPainter(context) }
    Image(painter, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}

@Composable
internal fun AutoMixPlayerCover(art: PlayerArtwork, frames: AutoMixCoverFrames?, modifier: Modifier) {
    val viewMode by MusickaPreferences.viewMode.collectAsState()
    when (viewMode) {
        NowPlayingViewMode.VINYL -> {
            Box(modifier = Modifier.fillMaxSize()) {
                MusickaVinylDisc(
                    art = art,
                    modifier = modifier,
                )
            }
        }
        NowPlayingViewMode.POSTER -> {
            Box(modifier = Modifier.fillMaxSize()) {
                AutoMixCover(frames, Modifier.fillMaxSize(), blur = true) { artworkModifier ->
                    AsyncImage(
                        model = art.request,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onState = art::onState,
                        modifier = artworkModifier,
                    )
                }
                // Smooth bottom vignette for crisp contrast in Poster mode.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.55f to Color.Black.copy(alpha = 0.25f),
                                1.0f to Color.Black.copy(alpha = 0.82f),
                            ),
                        ),
                )
            }
        }
        NowPlayingViewMode.DEFAULT -> {
            AutoMixCover(frames, modifier, blur = true) { artworkModifier ->
                AsyncImage(
                    model = art.request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onState = art::onState,
                    modifier = artworkModifier,
                )
            }
        }
    }
}

/**
 * Custom dark MusickaPH vinyl record disc matching the reference design:
 * - Concentric grooves with subtle specular sheen
 * - Circular album cover art centered inside a crisp Crimson Red (#E11D48) ring
 * - Dark spindle hole
 */
@Composable
internal fun MusickaVinylDisc(
    art: PlayerArtwork,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) / 2f
            val bg = Color.Transparent
            val rim = Color(0xFF141418)
            val vinyl = Color(0xFF0C0C0E)

            drawRect(bg)
            drawCircle(color = rim, radius = radius * 0.92f, center = center)
            drawCircle(
                color = Color(0xFF2B2B30),
                radius = radius * 0.91f,
                center = center,
                style = Stroke(width = radius * 0.014f),
            )
            drawCircle(color = vinyl, radius = radius * 0.86f, center = center)

            // Crisp concentric vinyl grooves
            val grooveFractions = floatArrayOf(0.80f, 0.74f, 0.68f, 0.62f, 0.56f, 0.50f, 0.44f, 0.39f)
            val grooveColors = longArrayOf(
                0xFF26262B, 0xFF1A1A1E, 0xFF28282D, 0xFF1C1C20,
                0xFF25252A, 0xFF1B1B1F, 0xFF27272C, 0xFF1D1D22,
            )
            for (i in grooveFractions.indices) {
                drawCircle(
                    color = Color(grooveColors[i]),
                    radius = radius * grooveFractions[i],
                    center = center,
                    style = Stroke(width = maxOf(1f, radius * 0.007f)),
                )
            }

            // Opposing specular sheen arcs across grooves
            val sheenDiameter = radius * 1.40f
            val sheenTopLeft = Offset(center.x - sheenDiameter / 2f, center.y - sheenDiameter / 2f)
            val sheenSize = Size(sheenDiameter, sheenDiameter)
            val sheenStroke = Stroke(width = radius * 0.08f, cap = StrokeCap.Round)
            drawArc(
                color = Color.White.copy(alpha = 0.085f),
                startAngle = 212f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = sheenTopLeft,
                size = sheenSize,
                style = sheenStroke,
            )
            drawArc(
                color = Color.White.copy(alpha = 0.06f),
                startAngle = 32f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = sheenTopLeft,
                size = sheenSize,
                style = sheenStroke,
            )
        }

        // Center circular album artwork with crisp Crimson Red ring
        AsyncImage(
            model = art.request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = art::onState,
            modifier = Modifier
                .fillMaxSize(0.36f)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .border(
                    width = 2.5.dp,
                    color = Color(0xFFE11D48),
                    shape = androidx.compose.foundation.shape.CircleShape,
                ),
        )

        // Center spindle hole
        Box(
            modifier = Modifier
                .fillMaxSize(0.065f)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0xFF09090B))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.25f),
                    shape = androidx.compose.foundation.shape.CircleShape,
                ),
        )
    }
}

/**
 * Animated stationary tonearm overlay rendered on top of the spinning vinyl
 * disc (never rotates with the record). Pivots smoothly onto the grooves while
 * playing and rests slightly lifted off when paused, tipped in Crimson Red.
 */
@Composable
internal fun VinylTonearmOverlay(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val angle by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPlaying) 22f else 6f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 480),
        label = "tonearmAngle",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val pivot = Offset(size.width * 0.87f, size.height * 0.14f)
        val armLength = size.height * 0.34f
        val rad = Math.toRadians((90f + angle).toDouble())
        val tip = Offset(
            x = pivot.x + (kotlin.math.cos(rad) * armLength).toFloat(),
            y = pivot.y + (kotlin.math.sin(rad) * armLength).toFloat(),
        )
        // Pivot base
        drawCircle(color = Color(0xFF2B2B32), radius = size.minDimension * 0.042f, center = pivot)
        drawCircle(color = Color(0xFF141418), radius = size.minDimension * 0.022f, center = pivot)
        // Arm shaft
        drawLine(
            color = Color(0xFFC8C8D0),
            start = pivot,
            end = tip,
            strokeWidth = maxOf(3f, size.minDimension * 0.014f),
            cap = StrokeCap.Round,
        )
        // Crimson Red cartridge tip
        val tipDir = Offset(
            x = kotlin.math.cos(rad).toFloat(),
            y = kotlin.math.sin(rad).toFloat(),
        )
        val cartridgeStart = Offset(
            x = tip.x - tipDir.x * size.minDimension * 0.03f,
            y = tip.y - tipDir.y * size.minDimension * 0.03f,
        )
        val cartridgeEnd = Offset(
            x = tip.x + tipDir.x * size.minDimension * 0.032f,
            y = tip.y + tipDir.y * size.minDimension * 0.032f,
        )
        drawLine(
            color = Color(0xFFE11D48),
            start = cartridgeStart,
            end = cartridgeEnd,
            strokeWidth = maxOf(5f, size.minDimension * 0.028f),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Smoothly rotates the MusickaPH vinyl record while [isPlaying] is true and
 * [MusickaPreferences.viewMode] is [NowPlayingViewMode.VINYL], pausing cleanly
 * at its exact current angle when paused.
 */
@Composable
internal fun Modifier.rememberVinylSpin(isPlaying: Boolean): Modifier {
    val viewMode by MusickaPreferences.viewMode.collectAsState()
    val vinylMode = viewMode == NowPlayingViewMode.VINYL
    val rotation = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(isPlaying, vinylMode) {
        if (!vinylMode) {
            rotation.snapTo(0f)
        } else if (isPlaying) {
            val start = rotation.value % 360f
            rotation.snapTo(start)
            rotation.animateTo(
                targetValue = start + 360f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    animation = androidx.compose.animation.core.tween(
                        durationMillis = 20_000,
                        easing = androidx.compose.animation.core.LinearEasing,
                    ),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
                ),
            )
        } else {
            rotation.stop()
        }
    }
    return graphicsLayer {
        rotationZ = if (vinylMode) rotation.value else 0f
    }
}

/**
 * Sleek 3-way segmented pill toggle (`Default` / `Vinyl` / `Poster`) with
 * semi-transparent dark backdrop and subtle haptic feedback.
 */
@Composable
internal fun VinylModeTogglePill(modifier: Modifier = Modifier) {
    val viewMode by MusickaPreferences.viewMode.collectAsState()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(Color(0xAA09090B))
            .border(width = 0.75.dp, color = Color.White.copy(alpha = 0.18f), shape = shape)
            .padding(3.dp),
    ) {
        NowPlayingViewMode.entries.forEach { mode ->
            val selected = mode == viewMode
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (selected) Color(0xFFE11D48) else Color.Transparent)
                    .clickable {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        MusickaPreferences.setViewMode(mode)
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mode.label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
