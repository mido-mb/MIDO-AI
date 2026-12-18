package com.example.ui.components

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiEngine
import com.example.data.model.CharacterExpression
import com.example.ui.theme.LocalMidoPalette
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.random.Random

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
    showTopControls: Boolean = true
) {
    val palette = LocalMidoPalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val maxDragPx = with(density) { 140.dp.toPx() }

    // Animated Stage Accent Color per engine (crossfades smoothly on switch)
    val animatedStageColor = animateColorAsState(
        targetValue = engine.stageColor,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 300),
        label = "stage_accent_color"
    )

    // Irregular blinks continue while the character is thinking or speaking.
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(baseExpression, isStreamingTalking, isVoiceListening, reduceMotion) {
        isBlinking = false
        if (!reduceMotion && baseExpression != CharacterExpression.ERROR && baseExpression != CharacterExpression.HAPPY) {
            while (true) {
                delay(Random.nextLong(2800L, 6201L))
                isBlinking = true
                delay(90L)
                isBlinking = false
            }
        }
    }

    var talkFrame by remember { mutableStateOf(false) }
    LaunchedEffect(isStreamingTalking, talkTokenSequence, reduceMotion) {
        if (isStreamingTalking) {
            talkFrame = true
            if (reduceMotion) return@LaunchedEffect
            delay(100L)
            talkFrame = false
        } else {
            talkFrame = false
        }
    }

    val displayedExpression = when {
        tapReactionText != null || shareGreetingText != null -> CharacterExpression.HAPPY
        baseExpression == CharacterExpression.HAPPY -> CharacterExpression.HAPPY
        baseExpression == CharacterExpression.ERROR -> CharacterExpression.ERROR
        baseExpression == CharacterExpression.WAITING -> CharacterExpression.WAITING
        isBlinking -> CharacterExpression.BLINK
        isVoiceListening -> CharacterExpression.THINKING
        baseExpression == CharacterExpression.THINKING -> CharacterExpression.THINKING
        isStreamingTalking -> if (talkFrame) CharacterExpression.TALKING else CharacterExpression.IDLE
        else -> baseExpression
    }

    val breathScaleX = remember { Animatable(1f) }
    val breathScaleY = remember { Animatable(1f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            breathScaleX.snapTo(1f)
            breathScaleY.snapTo(1f)
        } else {
            while (true) {
                launch { breathScaleX.animateTo(1.008f, tween(2800, easing = FastOutSlowInEasing)) }
                breathScaleY.animateTo(1.015f, tween(2800, easing = FastOutSlowInEasing))
                delay(650L)
                launch { breathScaleX.animateTo(1f, tween(3200, easing = FastOutSlowInEasing)) }
                breathScaleY.animateTo(1f, tween(3200, easing = FastOutSlowInEasing))
                delay(850L)
            }
        }
    }

    val tapBounceScale = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if ((tapReactionText != null || shareGreetingText != null) && !reduceMotion) 1.07f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "tap_bounce_scale"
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

    val launchWaveRotation = remember { Animatable(0f) }
    LaunchedEffect(showLaunchGreeting, reduceMotion) {
        if (!showLaunchGreeting || reduceMotion) {
            launchWaveRotation.snapTo(0f)
        } else {
            repeat(2) {
                launchWaveRotation.animateTo(3.5f, tween(260, easing = FastOutSlowInEasing))
                launchWaveRotation.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                launchWaveRotation.animateTo(-3.5f, tween(260, easing = FastOutSlowInEasing))
                launchWaveRotation.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            }
        }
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
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            animatedStageColor.value,
                            animatedStageColor.value.copy(alpha = 0.88f)
                        )
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Stitch radial glow, subtle sparkles, and voice acoustic ripples
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerOffset = Offset(size.width / 2f, size.height * 0.55f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.08f),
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
                    color = Color.White.copy(alpha = 0.20f),
                    radius = baseRadius + rmsBonus,
                    center = centerOffset
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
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

        // Character portrait stays anchored flush to the bottom of the stage and tracks finger swipe identically.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxHeight()
                .aspectRatio(1f)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AiEngine.individualEngines.forEach { stageEngine ->
                        val stageExpression = if (stageEngine == activeSpeakingEngine) {
                            displayedExpression
                        } else {
                            CharacterExpression.IDLE
                        }
                        AnimatedContent(
                            targetState = Pair(stageEngine, stageExpression),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            transitionSpec = {
                                val duration = when {
                                    reduceMotion -> 0
                                    initialState.first != targetState.first -> 300
                                    initialState.second in setOf(
                                        CharacterExpression.BLINK,
                                        CharacterExpression.TALKING,
                                        CharacterExpression.IDLE
                                    ) || targetState.second in setOf(
                                        CharacterExpression.BLINK,
                                        CharacterExpression.TALKING,
                                        CharacterExpression.IDLE
                                    ) -> 0
                                    else -> 140
                                }
                                fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
                            },
                            label = "group_character_asset"
                        ) { (stageEngine, expression) ->
                            Image(
                                painter = painterResource(id = engineExpressionDrawable(stageEngine, expression)),
                                contentDescription = "${stageEngine.displayName} character",
                                alignment = Alignment.BottomCenter,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val active = stageEngine == activeSpeakingEngine
                                        val focusScale = if (active && isStreamingTalking) 1.06f else 1f
                                        scaleX = breathScaleX.value * tapBounceScale.value * focusScale
                                        scaleY = breathScaleY.value * tapBounceScale.value * focusScale
                                        alpha = if (active) 1f else 0.72f
                                        rotationZ = launchWaveRotation.value
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                            )
                        }
                    }
                }
            } else {
            AnimatedContent(
                targetState = Pair(engine, displayedExpression),
                transitionSpec = {
                    val duration = when {
                        reduceMotion -> 0
                        initialState.first != targetState.first -> 300
                        initialState.second in setOf(
                            CharacterExpression.BLINK,
                            CharacterExpression.TALKING,
                            CharacterExpression.IDLE
                        ) || targetState.second in setOf(
                            CharacterExpression.BLINK,
                            CharacterExpression.TALKING,
                            CharacterExpression.IDLE
                        ) -> 0
                        else -> 140
                    }
                    fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
                },
                label = "character_asset_crossfade"
            ) { (eng, expr) ->
                Image(
                    painter = painterResource(id = engineExpressionDrawable(eng, expr)),
                    contentDescription = characterDescription,
                    alignment = Alignment.BottomCenter,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = breathScaleX.value * tapBounceScale.value
                            scaleY = breathScaleY.value * tapBounceScale.value
                            rotationZ = launchWaveRotation.value
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                )
            }
            }

            // Speech bubble for Launch moment, Tap Reaction, or Shared item
            AnimatedVisibility(
                visible = activeBubbleText != null,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(300)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 8.dp)
            ) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = 4.dp,
                        bottomEnd = 16.dp
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD0ECFF)),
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

            // Voice Listening Live Indicator
            if (isVoiceListening) {
                Surface(
                    color = Color.Black.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(50.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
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
        }

        // Top Navigation and Clean MIDO AI Wordmark (never covers character face)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = if (showTopControls) Arrangement.SpaceBetween else Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showTopControls) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("history_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.16f)),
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
                                    .background(Color.Black.copy(alpha = 0.16f)),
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
                color = Color.Black.copy(alpha = 0.20f),
                shape = RoundedCornerShape(50.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier.testTag("mido_ai_wordmark")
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
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.16f)),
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
