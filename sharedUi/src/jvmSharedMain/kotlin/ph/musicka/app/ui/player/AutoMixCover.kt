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
    val vinylMode by MusickaPreferences.vinylMode.collectAsState()
    if (vinylMode) {
        MusickaVinylDisc(modifier = modifier)
        // Keep the Coil request loaded so palette extraction and state callbacks stay healthy.
        AsyncImage(
            model = art.request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = art::onState,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0f },
        )
    } else {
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

/**
 * Custom dark MusickaPH vinyl record disc drawn with crisp vector geometry:
 * concentric grooves, subtle specular sheen, violet-to-cyan gradient center
 * label, and dark spindle hole.
 */
@Composable
internal fun MusickaVinylDisc(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f
        val bg = Color(0xFF09090B)
        val rim = Color(0xFF121216)
        val vinyl = Color(0xFF0E0E10)
        val crimson = Color(0xFFE11D48)
        val crimsonBright = Color(0xFFFF2E4C)

        drawRect(bg)
        drawCircle(color = rim, radius = radius * 0.90f, center = center)
        drawCircle(
            color = Color(0xFF2A2A2A),
            radius = radius * 0.89f,
            center = center,
            style = Stroke(width = radius * 0.015f),
        )
        drawCircle(color = vinyl, radius = radius * 0.84f, center = center)

        // Concentric vinyl grooves
        val grooveFractions = floatArrayOf(0.76f, 0.68f, 0.60f, 0.52f, 0.44f, 0.37f)
        val grooveColors = longArrayOf(0xFF232326, 0xFF1D1D20, 0xFF252529, 0xFF1C1C1F, 0xFF242428, 0xFF1F1F23)
        for (i in grooveFractions.indices) {
            drawCircle(
                color = Color(grooveColors[i]),
                radius = radius * grooveFractions[i],
                center = center,
                style = Stroke(width = maxOf(1f, radius * 0.007f)),
            )
        }

        // Subtle opposing specular sheen arcs across vinyl grooves
        val sheenDiameter = radius * 1.36f
        val sheenTopLeft = Offset(center.x - sheenDiameter / 2f, center.y - sheenDiameter / 2f)
        val sheenSize = Size(sheenDiameter, sheenDiameter)
        val sheenStroke = Stroke(width = radius * 0.08f, cap = StrokeCap.Round)
        drawArc(
            color = Color.White.copy(alpha = 0.09f),
            startAngle = 212f,
            sweepAngle = 56f,
            useCenter = false,
            topLeft = sheenTopLeft,
            size = sheenSize,
            style = sheenStroke,
        )
        drawArc(
            color = Color.White.copy(alpha = 0.065f),
            startAngle = 32f,
            sweepAngle = 56f,
            useCenter = false,
            topLeft = sheenTopLeft,
            size = sheenSize,
            style = sheenStroke,
        )

        // Thin Crimson Red ring around the center label
        drawCircle(color = Color(0xFF18181D), radius = radius * 0.31f, center = center)
        drawCircle(
            color = crimson,
            radius = radius * 0.295f,
            center = center,
            style = Stroke(width = maxOf(2f, radius * 0.018f)),
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(crimson, crimsonBright),
                start = Offset(center.x - radius * 0.27f, center.y - radius * 0.27f),
                end = Offset(center.x + radius * 0.27f, center.y + radius * 0.27f),
            ),
            radius = radius * 0.27f,
            center = center,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = radius * 0.22f,
            center = center,
            style = Stroke(width = maxOf(1f, radius * 0.008f)),
        )

        // Spindle rim & hole
        drawCircle(color = rim, radius = radius * 0.08f, center = center)
        drawCircle(color = Color(0xFF0A0A0A), radius = radius * 0.055f, center = center)
    }
}

/**
 * Smoothly rotates the MusickaPH vinyl record while [isPlaying] is true and
 * [MusickaPreferences.vinylMode] is active, pausing cleanly at its exact current
 * angle when paused. In Cover Art mode, stays crisp and stationary at 0°.
 */
@Composable
internal fun Modifier.rememberVinylSpin(isPlaying: Boolean): Modifier {
    val vinylMode by MusickaPreferences.vinylMode.collectAsState()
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
 * Discreet floating pill button letting users switch between Cover Art and Vinyl
 * mode directly on the Now Playing screen.
 */
@Composable
internal fun VinylModeTogglePill(modifier: Modifier = Modifier) {
    val vinylMode by MusickaPreferences.vinylMode.collectAsState()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(shape)
            .background(Color(0x99000000))
            .border(width = 0.75.dp, color = Color.White.copy(alpha = 0.22f), shape = shape)
            .clickable {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                MusickaPreferences.toggleVinylMode()
            }
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = if (vinylMode) "Vinyl" else "Cover Art",
            color = Color.White.copy(alpha = 0.95f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
