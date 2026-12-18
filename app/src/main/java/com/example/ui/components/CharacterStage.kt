package com.example.ui.components

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiEngine
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterState
import com.example.data.model.EngineActivity
import com.example.ui.theme.LocalMidoPalette

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    return remember(context, inspection) {
        if (inspection) false else isReduceMotionEnabled(context)
    }
}

private fun isReduceMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        ) == 0f
    }.getOrDefault(false)
}

/**
 * The character stage: one character on her own, or four rectangles in group chat.
 *
 * [engineActivities] is the real source of truth when the caller supplies it. Each engine carries
 * its own state, so one can be working on a task Mido gave it while the other three discuss and
 * listen, and nobody's clip depends on whose turn the discussion thinks it is. An empty map
 * means the caller hasn't been wired up yet, and the stage falls back to deriving states from the
 * older parameters, which keeps onboarding and an unmodified ChatScreen behaving sensibly.
 *
 * [clipsEnabled] and [reduceMotion] both land on the static artwork. The body never moves either
 * way: breathing, the tap bounce, the focus scale, the launch rotation and the blink and talk
 * frames are all gone, because Mido's rule is a character fixed to the bottom edge with the
 * movement inside the clip.
 *
 * [stageHeight] is whatever the caller pinned and the stage never argues with it. Nothing here
 * reads the keyboard, the composer or the message list, so typing can't shrink the character.
 *
 * [talkTokenSequence] is kept so existing call sites still compile. It drove the talk-frame
 * swapping, and video made it meaningless, so it's ignored on purpose rather than keying anything
 * that could restart a clip mid-reply.
 */
@Composable
fun CharacterStage(
    engine: AiEngine,
    baseExpression: CharacterExpression,
    isStreamingTalking: Boolean,
    stageHeight: Dp,
    showNewChatAction: Boolean,
    showLaunchGreeting: Boolean,
    launchGreetingText: String,
    reduceMotion: Boolean,
    onCharacterTap: () -> Unit,
    onOpenHistory: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    activeSpeakingEngine: AiEngine = engine,
    talkTokenSequence: Int = 0,
    isVoiceListening: Boolean = false,
    voiceRms: Float = 0f,
    tapReactionText: String? = null,
    shareGreetingText: String? = null,
    swipeOffsetPx: Float = 0f,
    onSwipeOffsetChanged: (Float) -> Unit = {},
    onSwipeRelease: (Float) -> Unit = {},
    showTopControls: Boolean = true,
    engineActivities: Map<AiEngine, EngineActivity> = emptyMap(),
    clipsEnabled: Boolean = true,
    onLaughFinished: (AiEngine) -> Unit = {}
) {
    val palette = LocalMidoPalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val maxDragPx = with(density) { 140.dp.toPx() }
    val clipsOn = clipsEnabled && !reduceMotion
    val crossfadeMillis = if (reduceMotion) 0 else 220

    val requestedStates = resolveRequestedStates(
        engine = engine,
        engineActivities = engineActivities,
        baseExpression = baseExpression,
        isStreamingTalking = isStreamingTalking,
        isVoiceListening = isVoiceListening,
        activeSpeakingEngine = activeSpeakingEngine,
        hasTapReaction = tapReactionText != null || shareGreetingText != null
    )
    // A new reaction line is a new tap, so it earns a new laugh even if the state never left
    // laughing in between.
    val soloEngine = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine
    val playbacks = rememberCharacterPlaybacks(
        requested = requestedStates,
        replayKeys = AiEngine.individualEngines.associateWith { individual ->
            // A fresh startedAt is a fresh laugh, and so is a fresh tap line.
            Pair(
                engineActivities[individual]?.startedAt,
                if (individual == soloEngine) tapReactionText ?: shareGreetingText else null
            )
        },
        onLaughFinished = onLaughFinished
    )
    val clips = rememberCharacterClips(playbacks)

    // The stage colour follows the clip rather than fighting it. Idle and working have the engine
    // colour baked in, the rest are almost white, and painting blue behind a white clip would
    // show its square edge as a card floating in the middle of the stage. In group chat each
    // In group chat each rectangle carries its own colour, so the stage behind them stays soft light blue.
    val stageTargetColor = if (engine == AiEngine.GROUP) {
        Color(0xFF89D3F8)
    } else {
        characterClipBackground(engine, clips[engine], clipsOn)
    }
    val animatedStageColor = animateColorAsState(
        targetValue = stageTargetColor,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 260),
        label = "stage_accent_color"
    )

    val voiceListeningPulse = if (isVoiceListening && !reduceMotion) {
        rememberInfiniteTransition(label = "voice_listening_pulse").animateFloat(
            initialValue = 0.95f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "voice_pulse"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    val characterDescription = stringResource(R.string.cd_character_stage)

    val activeBubbleText = when {
        !shareGreetingText.isNullOrBlank() -> shareGreetingText
        !tapReactionText.isNullOrBlank() -> tapReactionText
        showLaunchGreeting -> launchGreetingText
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight)
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            // Flat, where there used to be a vertical gradient. A gradient behind an opaque
            // square clip draws a seam along every edge of that square; the glow over the top
            // is what gives the stage its depth now.
            .background(animatedStageColor.value)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Swipe and tap cover the whole stage now, not a square in the middle of it. The
        // character still tracks the finger exactly, and the bubble in ChatScreen still moves
        // the same way, because both read the same offset.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(reduceMotion) {
                    var cumulativeDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            cumulativeDrag = 0f
                        },
                        onDragEnd = {
                            val releaseValue = cumulativeDrag
                            cumulativeDrag = 0f
                            onSwipeRelease(releaseValue)
                        },
                        onDragCancel = {
                            cumulativeDrag = 0f
                            onSwipeOffsetChanged(0f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            cumulativeDrag = (cumulativeDrag + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                            onSwipeOffsetChanged(cumulativeDrag)
                        }
                    )
                }
                .graphicsLayer {
                    translationX = swipeOffsetPx
                }
                .testTag("character_stage_tap_area")
                .semantics {
                    contentDescription = characterDescription
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button
                ) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCharacterTap()
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            if (engine == AiEngine.GROUP) {
                GroupCharacterRectangles(
                    playbacks = playbacks,
                    clips = clips,
                    engineActivities = engineActivities,
                    clipsOn = clipsOn,
                    crossfadeMillis = crossfadeMillis,
                    reduceMotion = reduceMotion
                )
            } else {
                val playback = playbacks[engine]
                CharacterClipView(
                    clip = clips[engine],
                    posterRes = characterPosterDrawable(
                        engine,
                        playback?.state ?: CharacterState.NORMAL
                    ),
                    clipsOn = clipsOn,
                    crossfadeMillis = crossfadeMillis,
                    contentDescription = characterDescription,
                    onClipFinished = { playback?.onClipFinished?.invoke() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Glow, sparkles and the voice rings sit over the character rather than behind her. The
        // clips are opaque, so a glow behind one would stop dead at its edge and draw the
        // square for you; over the top it runs straight across and the edge disappears. The
        // alphas came down accordingly, so it reads as light and not as fog over her face.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerOffset = Offset(size.width / 2f, size.height * 0.55f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = centerOffset,
                    radius = size.width * 0.65f
                ),
                center = centerOffset,
                radius = size.width * 0.65f
            )

            // Voice input acoustic rings when listening
            if (isVoiceListening) {
                val baseRadius = size.width * 0.35f * voiceListeningPulse.value
                val rmsBonus = (voiceRms.coerceIn(0f, 10f) * 6f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f),
                    radius = baseRadius + rmsBonus,
                    center = centerOffset
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.09f),
                    radius = (baseRadius + rmsBonus) * 1.25f,
                    center = centerOffset
                )
            }

            // Decorative soft sparkles
            val sparkles = listOf(
                Offset(size.width * 0.18f, size.height * 0.32f) to 2.2f,
                Offset(size.width * 0.82f, size.height * 0.28f) to 2.8f,
                Offset(size.width * 0.12f, size.height * 0.72f) to 1.8f,
                Offset(size.width * 0.88f, size.height * 0.65f) to 2.5f,
                Offset(size.width * 0.50f, size.height * 0.15f) to 2.0f
            )
            sparkles.forEach { (pos, r) ->
                drawCircle(Color.White.copy(alpha = 0.45f), radius = r.dp.toPx(), center = pos)
            }
        }

        // Speech bubble for Launch moment, Tap Reaction, or Shared item
        AnimatedVisibility(
            visible = activeBubbleText != null,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 54.dp, end = 12.dp)
        ) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = 4.dp,
                    bottomEnd = 16.dp
                ),
                border = BorderStroke(1.dp, Color(0xFFD0ECFF)),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = activeBubbleText ?: "",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = palette.navyText,
                        fontSize = 12.5.sp
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // What she's doing, when the ViewModel has something specific to say about it. Only a
        // real label shows here; the stage doesn't invent one for solo chat.
        val soloLabel = if (engine == AiEngine.GROUP) null else engineActivities[engine]?.label
        if (!soloLabel.isNullOrBlank() && !isVoiceListening) {
            StageLabelChip(
                text = soloLabel,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
            )
        }

        // Voice Listening Live Indicator
        if (isVoiceListening) {
            Surface(
                color = Color.Black.copy(alpha = 0.38f),
                shape = RoundedCornerShape(50.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF3B30))
                            .graphicsLayer {
                                scaleX = voiceListeningPulse.value
                                scaleY = voiceListeningPulse.value
                            }
                    )
                    Text(
                        text = "جارٍ الاستماع بالصوت...",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }

        // Top Navigation and Clean MIDO AI Wordmark (wordmark stays dead-center regardless of button count)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            if (showTopControls) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("history_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.cd_open_history),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (showNewChatAction) {
                        IconButton(
                            onClick = onNewChat,
                            modifier = Modifier.testTag("new_chat_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddComment,
                                    contentDescription = stringResource(R.string.cd_new_chat),
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Clean "MIDO AI" wordmark badge
            Surface(
                color = Color.Black.copy(alpha = 0.26f),
                shape = RoundedCornerShape(50.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("mido_ai_wordmark")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                    Text(
                        text = "MIDO AI",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            color = Color.White
                        )
                    )
                }
            }

            if (showTopControls) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .testTag("settings_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Group chat as four rectangles that use the stage.
 *
 * This used to be a row of four inside a square box centred on the stage, which at a 30% stage
 * gave four columns about 60dp wide with empty colour either side, and at 50% gave four narrow
 * columns with most of the height empty above them. Two by two uses the width and the height,
 * and each rectangle comes out close to the shape of a clip, so the characters are roughly twice
 * the size they were.
 *
 * Every rectangle plays its own engine's state and paints its own background to match that clip,
 * which is the whole point of per-engine activity: Groq can be at the computer on orange while
 * Gemini explains on white and the other two listen. An engine doing nothing dims a little when
 * somebody else is busy. Listeners don't dim, because listening is taking part.
 */
@Composable
private fun GroupCharacterRectangles(
    playbacks: Map<AiEngine, CharacterPlayback>,
    clips: Map<AiEngine, ResolvedCharacterClip?>,
    engineActivities: Map<AiEngine, EngineActivity>,
    clipsOn: Boolean,
    crossfadeMillis: Int,
    reduceMotion: Boolean
) {
    val somebodyBusy = AiEngine.individualEngines.any { engine ->
        val activity = engineActivities[engine]
        val state = playbacks[engine]?.state ?: CharacterState.NORMAL
        activity?.busy == true || state in BUSY_STATES
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // Clear of the top controls, so no rectangle starts underneath the wordmark.
            .padding(top = 50.dp, start = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AiEngine.individualEngines.chunked(2).forEach { rowEngines ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowEngines.forEach { stageEngine ->
                    key(stageEngine) {
                        val playback = playbacks[stageEngine]
                        val state = playback?.state ?: CharacterState.NORMAL
                        val activity = engineActivities[stageEngine]
                        val rectangleColor = animateColorAsState(
                            targetValue = characterClipBackground(stageEngine, clips[stageEngine], clipsOn),
                            animationSpec = tween(durationMillis = if (reduceMotion) 0 else 260),
                            label = "group_rectangle_color"
                        )
                        val rectangleAlpha = animateFloatAsState(
                            targetValue = if (somebodyBusy && state == CharacterState.NORMAL && activity?.busy != true) {
                                0.78f
                            } else {
                                1f
                            },
                            animationSpec = tween(durationMillis = if (reduceMotion) 0 else 260),
                            label = "group_rectangle_alpha"
                        )
                        val shape = RoundedCornerShape(18.dp)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer { alpha = rectangleAlpha.value }
                                .clip(shape)
                                .background(rectangleColor.value)
                                .border(1.5.dp, Color.White.copy(alpha = 0.65f), shape)
                                .testTag("group_rectangle_${stageEngine.id}"),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            CharacterClipView(
                                clip = clips[stageEngine],
                                posterRes = characterPosterDrawable(stageEngine, state),
                                clipsOn = clipsOn,
                                crossfadeMillis = crossfadeMillis,
                                contentDescription = "${stageEngine.displayName} character",
                                onClipFinished = { playback?.onClipFinished?.invoke() },
                                modifier = Modifier.fillMaxSize()
                            )

                            // The hoodies tell them apart once you know the colours. The name
                            // tells you before that, and it matters most when a clip is white.
                            Surface(
                                color = Color.Black.copy(alpha = 0.34f),
                                shape = RoundedCornerShape(50.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = stageEngine.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        fontSize = 10.sp
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            val label = activity?.label?.takeIf { it.isNotBlank() }
                                ?: defaultStateLabel(state)
                            if (label != null) {
                                StageLabelChip(
                                    text = label,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 6.dp, start = 6.dp, end = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val BUSY_STATES = setOf(
    CharacterState.THINKING,
    CharacterState.EXPLAINING,
    CharacterState.SEARCHING,
    CharacterState.WORKING
)

/** One short line under a character, readable on a white clip and on an engine colour alike. */
@Composable
private fun StageLabelChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.Black.copy(alpha = 0.52f),
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 11.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/**
 * What a rectangle says when the ViewModel hasn't given it words of its own.
 *
 * Normal and laughing say nothing. A label under a character who is just standing there is noise,
 * and one under a laugh explains a joke.
 */
private fun defaultStateLabel(state: CharacterState): String? = when (state) {
    CharacterState.LISTENING -> "يستمع…"
    CharacterState.THINKING -> "يفكر…"
    CharacterState.EXPLAINING -> "يشرح…"
    CharacterState.SEARCHING -> "يبحث…"
    CharacterState.WORKING -> "يخدم في الحاسوب…"
    CharacterState.CONFUSION -> "وقع مشكل"
    CharacterState.NORMAL, CharacterState.LAUGHING -> null
}

/**
 * One requested state per engine.
 *
 * A supplied activity map is taken at its word, including engines it doesn't mention, which are
 * normal. Guessing for the missing ones would let the stage contradict the ViewModel about an
 * engine that's busy on its own task.
 *
 * The fallback below is only for callers that pass nothing. It still follows Mido's rules as far
 * as the old parameters allow: in group chat whoever holds the turn thinks and then explains,
 * the other three listen while that one speaks, and everybody listens while Mido dictates.
 * Slow waiting maps to thinking, never to searching, because nothing is actually being looked up.
 */
private fun resolveRequestedStates(
    engine: AiEngine,
    engineActivities: Map<AiEngine, EngineActivity>,
    baseExpression: CharacterExpression,
    isStreamingTalking: Boolean,
    isVoiceListening: Boolean,
    activeSpeakingEngine: AiEngine,
    hasTapReaction: Boolean
): Map<AiEngine, CharacterState> {
    if (engineActivities.isNotEmpty()) {
        return AiEngine.individualEngines.associateWith { individual ->
            engineActivities[individual]?.state ?: CharacterState.NORMAL
        }
    }

    val leadState = when {
        hasTapReaction -> CharacterState.LAUGHING
        baseExpression == CharacterExpression.ERROR -> CharacterState.CONFUSION
        isVoiceListening -> CharacterState.LISTENING
        isStreamingTalking -> CharacterState.EXPLAINING
        baseExpression == CharacterExpression.HAPPY -> CharacterState.LAUGHING
        baseExpression == CharacterExpression.THINKING -> CharacterState.THINKING
        baseExpression == CharacterExpression.WAITING -> CharacterState.THINKING
        baseExpression == CharacterExpression.TALKING -> CharacterState.EXPLAINING
        else -> CharacterState.NORMAL
    }

    if (engine != AiEngine.GROUP) {
        return AiEngine.individualEngines.associateWith { individual ->
            if (individual == engine) leadState else CharacterState.NORMAL
        }
    }

    if (isVoiceListening) {
        return AiEngine.individualEngines.associateWith { CharacterState.LISTENING }
    }
    val speaker = if (activeSpeakingEngine == AiEngine.GROUP) AiEngine.GEMINI else activeSpeakingEngine
    val speakerBusy = leadState in BUSY_STATES
    return AiEngine.individualEngines.associateWith { individual ->
        when {
            individual == speaker -> leadState
            speakerBusy -> CharacterState.LISTENING
            else -> CharacterState.NORMAL
        }
    }
}

/**
 * The still image behind a clip, and instead of one.
 *
 * It's the approved artwork for the nearest expression, so a character whose decoder wouldn't
 * start still looks like she's thinking rather than standing there blankly.
 */
@DrawableRes
private fun characterPosterDrawable(engine: AiEngine, state: CharacterState): Int {
    val expression = when (state) {
        CharacterState.NORMAL, CharacterState.LISTENING -> CharacterExpression.IDLE
        CharacterState.THINKING, CharacterState.SEARCHING -> CharacterExpression.THINKING
        CharacterState.EXPLAINING -> CharacterExpression.TALKING
        CharacterState.WORKING -> CharacterExpression.WAITING
        CharacterState.CONFUSION -> CharacterExpression.ERROR
        CharacterState.LAUGHING -> CharacterExpression.HAPPY
    }
    return engineExpressionDrawable(engine, expression)
}

@DrawableRes
private fun engineExpressionDrawable(engine: AiEngine, expression: CharacterExpression): Int {
    val targetEngine = if (engine == AiEngine.GROUP) AiEngine.GEMINI else engine
    return when (targetEngine) {
        AiEngine.GEMINI -> when (expression) {
            CharacterExpression.HAPPY -> R.drawable.char_gemini_happy
            CharacterExpression.IDLE -> R.drawable.char_gemini_idle
            CharacterExpression.BLINK -> R.drawable.char_gemini_blink
            CharacterExpression.THINKING -> R.drawable.char_gemini_thinking
            CharacterExpression.TALKING -> R.drawable.char_gemini_talking
            CharacterExpression.WAITING -> R.drawable.char_gemini_waiting
            CharacterExpression.ERROR -> R.drawable.char_gemini_error
        }
        AiEngine.GROQ -> when (expression) {
            CharacterExpression.HAPPY -> R.drawable.char_groq_happy
            CharacterExpression.IDLE -> R.drawable.char_groq_idle
            CharacterExpression.BLINK -> R.drawable.char_groq_blink
            CharacterExpression.THINKING -> R.drawable.char_groq_thinking
            CharacterExpression.TALKING -> R.drawable.char_groq_talking
            CharacterExpression.WAITING -> R.drawable.char_groq_waiting
            CharacterExpression.ERROR -> R.drawable.char_groq_error
        }
        AiEngine.OPENROUTER -> when (expression) {
            CharacterExpression.HAPPY -> R.drawable.char_openrouter_happy
            CharacterExpression.IDLE -> R.drawable.char_openrouter_idle
            CharacterExpression.BLINK -> R.drawable.char_openrouter_blink
            CharacterExpression.THINKING -> R.drawable.char_openrouter_thinking
            CharacterExpression.TALKING -> R.drawable.char_openrouter_talking
            CharacterExpression.WAITING -> R.drawable.char_openrouter_waiting
            CharacterExpression.ERROR -> R.drawable.char_openrouter_error
        }
        AiEngine.NVIDIA_NEMOTRON -> when (expression) {
            CharacterExpression.HAPPY -> R.drawable.char_nemotron_happy
            CharacterExpression.IDLE -> R.drawable.char_nemotron_idle
            CharacterExpression.BLINK -> R.drawable.char_nemotron_blink
            CharacterExpression.THINKING -> R.drawable.char_nemotron_thinking
            CharacterExpression.TALKING -> R.drawable.char_nemotron_talking
            CharacterExpression.WAITING -> R.drawable.char_nemotron_waiting
            CharacterExpression.ERROR -> R.drawable.char_nemotron_error
        }
        AiEngine.GROUP -> R.drawable.char_gemini_idle
    }
}
