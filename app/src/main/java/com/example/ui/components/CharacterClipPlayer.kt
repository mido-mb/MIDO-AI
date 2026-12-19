package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AiEngine
import com.example.data.model.CharacterState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One resolved clip file for a requested state.
 *
 * [clipState] is the state the file actually belongs to. It differs from the requested state
 * when a clip hasn't been made yet and the engine's idle clip stands in for it, which matters
 * because the idle clip carries the engine colour while the others are on a light background.
 */
internal data class ResolvedCharacterClip(
    val resId: Int,
    val clipState: CharacterState
) {
    val loops: Boolean get() = clipState.loops
}

/**
 * Finds `char_<engine>_<state>.mp4` by name at runtime.
 *
 * Looking the file up by name rather than through `R.raw` is deliberate: listening and confusion
 * don't exist yet, and when they land, copying them into `res/raw/` is the whole job. No code
 * changes, no new branches. A missing clip falls back to the engine's idle clip, and a missing
 * idle clip (Nemotron, at the time of writing) falls back to the static PNG by returning null.
 */
@Suppress("DiscouragedApi")
internal fun resolveCharacterClip(
    context: Context,
    engine: AiEngine,
    state: CharacterState,
    useNewVideos: Boolean = true
): ResolvedCharacterClip? {
    val target = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine

    val clipPrefix = if (target == AiEngine.COHERE) "nemotron" else target.id

    fun lookup(clipState: CharacterState): Int {
        if (useNewVideos) {
            val fresh = context.resources.getIdentifier(
                "char_${clipPrefix}_${clipState.clipName}_new",
                "raw",
                context.packageName
            )
            if (fresh != 0) return fresh
        }
        return context.resources.getIdentifier(
            "char_${clipPrefix}_${clipState.clipName}",
            "raw",
            context.packageName
        )
    }

    val exact = lookup(state)
    if (exact != 0) return ResolvedCharacterClip(exact, state)
    if (state == CharacterState.NORMAL) return null
    val idle = lookup(CharacterState.NORMAL)
    return if (idle != 0) ResolvedCharacterClip(idle, CharacterState.NORMAL) else null
}

@Composable
internal fun rememberResolvedCharacterClip(
    engine: AiEngine,
    state: CharacterState,
    useNewVideos: Boolean = true
): ResolvedCharacterClip? {
    val context = LocalContext.current
    return remember(context, engine, state, useNewVideos) { resolveCharacterClip(context, engine, state, useNewVideos) }
}

/**
 * The colour to paint behind a clip so its square edge doesn't show.
 *
 * Measured from the delivered files rather than assumed: idle and working have the engine's own
 * stage colour baked in (Gemini #0BB4F6, Groq #F05138, OpenRouter #1E293B, Nemotron #76B900),
 * while thinking, searching, explaining and laughing are on an almost-white background. Painting
 * the stage blue behind a white clip would show a white card floating in the middle of it, so the
 * stage follows the clip instead. Static PNGs are transparent, so they keep the engine colour.
 *
 * Listening and confusion are assumed light, like the rest of that batch. If they arrive on the
 * engine colour, this one function is the only thing that needs to know.
 */
internal fun characterClipBackground(
    engine: AiEngine,
    clip: ResolvedCharacterClip?,
    clipsOn: Boolean
): Color {
    // Keep the Cohere video stage colour aligned with its existing green clip background to prevent seams.
    return if (engine == AiEngine.COHERE && clipsOn && clip != null) {
        Color(0xFF76B900)
    } else {
        engine.stageColor
    }
}

/** The state a character is really showing, plus the callback for a clip that plays once. */
internal class CharacterPlayback(
    val state: CharacterState,
    val onClipFinished: () -> Unit
)

/**
 * Turns a requested state into the one on screen, which only differs for laughing.
 *
 * Laughing plays once and hands back to normal even if whoever asked for it hasn't cleared the
 * flag yet, because a laugh on a loop looks wrong within about three seconds. It won't replay
 * until the request actually changes: either the state moves on and comes back, or [replayKey]
 * changes, which is how a second tap with a different reaction line gets a second laugh.
 * [onLaughFinished] also fires, so the ViewModel can clear its playful flag and stay in charge.
 */
@Composable
internal fun rememberCharacterPlayback(
    requested: CharacterState,
    replayKey: Any? = null,
    onLaughFinished: () -> Unit = {}
): CharacterPlayback {
    var laughConsumed by remember { mutableStateOf(false) }
    val latestOnLaughFinished by rememberUpdatedState(onLaughFinished)

    // Any real change of request arms the laugh again. The laugh finishing isn't a change of
    // request, so this doesn't run then and the laugh can't restart itself.
    LaunchedEffect(requested, replayKey) { laughConsumed = false }

    val state = if (requested == CharacterState.LAUGHING && laughConsumed) {
        CharacterState.NORMAL
    } else {
        requested
    }
    return CharacterPlayback(state) {
        laughConsumed = true
        latestOnLaughFinished()
    }
}

/**
 * A character, as video when there's a clip for it and as the static PNG when there isn't.
 *
 * One MediaPlayer per character, never two. Two players each would crossfade more literally, but
 * a group turn changes all four characters at once, so that peaks at eight decoders on a realme
 * C71. Instead the outgoing clip's last frame is grabbed off the TextureView and faded out over
 * the incoming one, which reads as a crossfade, can't flash black, and keeps the peak at four.
 * The poster PNG sits behind everything, so a decoder that refuses to start leaves a character
 * standing there rather than a hole.
 *
 * The body doesn't move. No breathing, no bounce, no scale, no rotation: the clip is fitted to
 * the container and anchored to its bottom edge, and every bit of movement is inside the file.
 * The player is keyed on the resolved file, so recompositions, streaming tokens, round-info text
 * and a listening-to-normal change that resolves to the same idle clip all leave it alone.
 */
@Composable
internal fun CharacterClipView(
    clip: ResolvedCharacterClip?,
    @DrawableRes posterRes: Int,
    clipsOn: Boolean,
    crossfadeMillis: Int,
    contentDescription: String?,
    onClipFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!clipsOn) {
        // Reduce motion, or clips switched off in settings: the approved static artwork.
        AnimatedContent(
            targetState = posterRes,
            modifier = modifier,
            transitionSpec = {
                fadeIn(tween(crossfadeMillis)) togetherWith fadeOut(tween(crossfadeMillis))
            },
            label = "character_static_crossfade"
        ) { res ->
            Image(
                painter = painterResource(id = res),
                contentDescription = contentDescription,
                alignment = Alignment.BottomCenter,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context) { ClipPlayerController(context.applicationContext) }

    var firstFrameResId by remember { mutableIntStateOf(0) }
    var failedResId by remember { mutableIntStateOf(0) }
    var videoAspect by remember { mutableFloatStateOf(1f) }
    var overlay by remember { mutableStateOf<Bitmap?>(null) }
    val overlayAlpha = remember { Animatable(0f) }
    val videoAlpha = remember { Animatable(1f) }
    val latestOnClipFinished by rememberUpdatedState(onClipFinished)

    // The controller outlives any one recomposition, so its callbacks write to snapshot state and
    // read the latest completion callback rather than capturing a stale one.
    remember(controller) {
        controller.onFirstFrame = { resId -> firstFrameResId = resId }
        controller.onError = { resId -> failedResId = resId }
        controller.onVideoSize = { width, height ->
            if (width > 0 && height > 0) videoAspect = width.toFloat() / height.toFloat()
        }
        controller.onFinished = { latestOnClipFinished() }
        controller
    }

    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    // Backgrounding releases the decoder instead of just pausing it. Four held decoders are
    // exactly what makes another app's video fail, and coming back reloads the current clip.
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> controller.suspend()
                Lifecycle.Event.ON_START -> controller.resume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keyed on the file itself. This is the never-restart rule, and it's also why a state change
    // that falls back to the clip already playing costs nothing.
    LaunchedEffect(clip?.resId, clip?.loops) {
        val target = clip
        if (target != null && controller.currentResId == target.resId && failedResId != target.resId) {
            return@LaunchedEffect
        }
        if (target == null && controller.currentResId == 0) return@LaunchedEffect

        val snapshot = controller.snapshot()
        if (snapshot != null) {
            overlay = snapshot
            overlayAlpha.snapTo(1f)
        }

        if (target == null) {
            controller.stop()
            videoAlpha.snapTo(0f)
        } else {
            if (failedResId == target.resId) failedResId = 0
            if (firstFrameResId == target.resId) firstFrameResId = 0
            // With a snapshot covering the swap, the new clip can come up at full strength under
            // it. Without one there's only the poster behind, so the clip fades in instead.
            videoAlpha.snapTo(if (snapshot != null) 1f else 0f)
            controller.play(target.resId, target.loops)
            // Wait for a real frame, but never hang on a device that doesn't report one.
            withTimeoutOrNull(FIRST_FRAME_TIMEOUT_MS) {
                snapshotFlow { firstFrameResId }.first { it == target.resId }
            }
        }

        if (crossfadeMillis > 0) {
            if (overlay != null) {
                overlayAlpha.animateTo(0f, tween(crossfadeMillis))
            } else if (target != null) {
                videoAlpha.animateTo(1f, tween(crossfadeMillis))
            }
        } else {
            overlayAlpha.snapTo(0f)
            if (target != null) videoAlpha.snapTo(1f)
        }
        overlay = null
    }

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        // Every delivered clip is square, and the aspect is read from the file anyway, so a
        // future clip in another shape still sits on the bottom edge at the right proportions.
        val clipWidth = minOf(maxWidth, maxHeight * videoAspect)
        val clipHeight = if (videoAspect > 0f) clipWidth / videoAspect else maxHeight
        val isVideoVisible = clip != null && failedResId != clip.resId

        Image(
            painter = painterResource(id = posterRes),
            contentDescription = contentDescription,
            alignment = Alignment.BottomCenter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Hide the static poster once the video has faded in so mismatched crops never ghost behind it.
                    alpha = if (isVideoVisible) (1f - videoAlpha.value).coerceIn(0f, 1f) else 1f
                }
        )

        AndroidView(
            factory = { viewContext ->
                TextureView(viewContext).apply {
                    isOpaque = false
                    // The stage owns tap and swipe; the video mustn't swallow either.
                    isClickable = false
                    isFocusable = false
                    controller.attach(this)
                }
            },
            modifier = Modifier
                .size(clipWidth, clipHeight)
                .align(Alignment.BottomCenter)
                .graphicsLayer {
                    alpha = if (clip == null || failedResId == clip.resId) 0f else videoAlpha.value
                }
        )

        overlay?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .size(clipWidth, clipHeight)
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = overlayAlpha.value }
            )
        }
    }
}

private const val FIRST_FRAME_TIMEOUT_MS = 700L

/**
 * Owns one MediaPlayer and the surface it draws into.
 *
 * Everything here runs on the main thread: Compose calls in from effects, and MediaPlayer
 * delivers its listeners on the looper of the thread that created it. That keeps the state
 * simple enough to reason about without locks.
 */
private class ClipPlayerController(private val appContext: Context) {
    var onFirstFrame: (Int) -> Unit = {}
    var onError: (Int) -> Unit = {}
    var onFinished: () -> Unit = {}
    var onVideoSize: (Int, Int) -> Unit = { _, _ -> }

    private var textureView: TextureView? = null
    private var surface: Surface? = null
    private var player: MediaPlayer? = null

    private var requestedResId = 0
    private var requestedLoops = true
    private var frameResId = 0
    private var videoWidth = 0
    private var videoHeight = 0
    private var suspended = false
    private var released = false

    val currentResId: Int get() = requestedResId

    fun attach(view: TextureView) {
        if (textureView === view) return
        textureView = view
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int
            ) {
                bindSurface(surfaceTexture)
            }

            override fun onSurfaceTextureSizeChanged(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int
            ) {
                applyTransform()
            }

            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                runCatching { player?.setSurface(null) }
                surface?.release()
                surface = null
                return true
            }

            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
        }
        if (view.isAvailable) view.surfaceTexture?.let { bindSurface(it) }
    }

    private fun bindSurface(surfaceTexture: SurfaceTexture) {
        surface?.release()
        val newSurface = Surface(surfaceTexture)
        surface = newSurface
        runCatching { player?.setSurface(newSurface) }
        applyTransform()
    }

    /** The last frame on screen, at half size, or null if nothing has been drawn yet. */
    fun snapshot(): Bitmap? {
        val view = textureView ?: return null
        if (!view.isAvailable || view.width <= 0 || view.height <= 0 || frameResId == 0) return null
        return runCatching {
            view.getBitmap(
                (view.width / 2).coerceAtLeast(1),
                (view.height / 2).coerceAtLeast(1)
            )
        }.getOrNull()
    }

    fun play(resId: Int, loops: Boolean) {
        if (released || resId == 0) return
        if (requestedResId == resId && requestedLoops == loops && (player != null || suspended)) return
        requestedResId = resId
        requestedLoops = loops
        if (!suspended) load()
    }

    fun stop() {
        requestedResId = 0
        releasePlayer()
    }

    fun suspend() {
        suspended = true
        releasePlayer()
    }

    fun resume() {
        if (released) return
        suspended = false
        if (requestedResId != 0 && player == null) load()
    }

    fun release() {
        released = true
        requestedResId = 0
        releasePlayer()
        textureView?.surfaceTextureListener = null
        textureView = null
        surface?.release()
        surface = null
    }

    private fun releasePlayer() {
        frameResId = 0
        val current = player
        player = null
        if (current != null) {
            current.setOnPreparedListener(null)
            current.setOnCompletionListener(null)
            current.setOnErrorListener(null)
            current.setOnInfoListener(null)
            current.setOnVideoSizeChangedListener(null)
            runCatching { current.stop() }
            runCatching { current.release() }
        }
    }

    private fun load() {
        val resId = requestedResId
        if (resId == 0 || suspended || released) return
        releasePlayer()

        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        val result = runCatching {
            // The clips have no audio track. Muting anyway means a future clip with one can't
            // surprise anybody, and the app never needs audio focus for a character.
            mediaPlayer.setVolume(0f, 0f)
            mediaPlayer.isLooping = requestedLoops
            surface?.let { mediaPlayer.setSurface(it) }
            mediaPlayer.setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) {
                    videoWidth = width
                    videoHeight = height
                    applyTransform()
                    onVideoSize(width, height)
                }
            }
            mediaPlayer.setOnPreparedListener { prepared ->
                if (player === prepared && !suspended) runCatching { prepared.start() }
            }
            mediaPlayer.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && player === mediaPlayer) {
                    frameResId = resId
                    onFirstFrame(resId)
                }
                false
            }
            mediaPlayer.setOnCompletionListener {
                // Looping clips don't complete. This is laughing, handing back to normal.
                if (player === mediaPlayer && !requestedLoops) onFinished()
            }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                if (player === mediaPlayer) {
                    releasePlayer()
                    onError(resId)
                }
                true
            }
            val descriptor = appContext.resources.openRawResourceFd(resId)
                ?: throw IllegalStateException("Missing character clip $resId")
            try {
                mediaPlayer.setDataSource(
                    descriptor.fileDescriptor,
                    descriptor.startOffset,
                    descriptor.length
                )
            } finally {
                runCatching { descriptor.close() }
            }
            mediaPlayer.prepareAsync()
        }
        if (result.isFailure) {
            if (player === mediaPlayer) releasePlayer()
            onError(resId)
        }
    }

    /**
     * Fits the clip inside the view and pushes it to the bottom edge.
     *
     * Compose already sizes the view to the clip's shape, so this is normally the identity. It's
     * here for the moment before the file reports its size, and for rounding, so the character
     * never stretches and never floats above the stage floor.
     */
    private fun applyTransform() {
        val view = textureView ?: return
        if (view.width <= 0 || view.height <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val viewWidth = view.width.toFloat()
        val viewHeight = view.height.toFloat()
        val scale = minOf(viewWidth / videoWidth, viewHeight / videoHeight)
        val shownWidth = videoWidth * scale
        val shownHeight = videoHeight * scale
        val matrix = Matrix()
        matrix.setScale(shownWidth / viewWidth, shownHeight / viewHeight, viewWidth / 2f, viewHeight / 2f)
        matrix.postTranslate(0f, (viewHeight - shownHeight) / 2f)
        view.setTransform(matrix)
    }
}

/**
 * Playback for every engine at once, in a stable order.
 *
 * The stage tracks all four even in solo chat, so switching engines doesn't throw away the fact
 * that a laugh already played.
 */
@Composable
internal fun rememberCharacterPlaybacks(
    requested: Map<AiEngine, CharacterState>,
    replayKeys: Map<AiEngine, Any?> = emptyMap(),
    onLaughFinished: (AiEngine) -> Unit = {}
): Map<AiEngine, CharacterPlayback> {
    val playbacks = mutableMapOf<AiEngine, CharacterPlayback>()
    for (engine in AiEngine.individualEngines) {
        playbacks[engine] = key(engine) {
            rememberCharacterPlayback(
                requested = requested[engine] ?: CharacterState.NORMAL,
                replayKey = replayKeys[engine],
                onLaughFinished = { onLaughFinished(engine) }
            )
        }
    }
    return playbacks
}

@Composable
internal fun rememberCharacterClips(
    playbacks: Map<AiEngine, CharacterPlayback>,
    useNewVideos: Boolean = true
): Map<AiEngine, ResolvedCharacterClip?> {
    val clips = mutableMapOf<AiEngine, ResolvedCharacterClip?>()
    for (engine in AiEngine.individualEngines) {
        clips[engine] = key(engine) {
            rememberResolvedCharacterClip(
                engine = engine,
                state = playbacks[engine]?.state ?: CharacterState.NORMAL,
                useNewVideos = useNewVideos
            )
        }
    }
    return clips
}

