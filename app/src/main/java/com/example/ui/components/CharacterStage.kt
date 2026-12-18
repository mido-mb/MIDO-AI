package com.example.ui.components

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    shareGreetingText: String? = null
) {
    val palette = LocalMidoPalette.current
    val view = LocalView.current

    // Animated Stage Accent Color per engine (crossfades smoothly on switch)
    val stageColor = engine.stageColor

    var isBlinking by remember { mutableStateOf(false) }
    var gazeRight by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(3600L, 7201L))
            gazeRight = !gazeRight
            isBlinking = true
            delay(Random.nextLong(70L, 121L))
            isBlinking = false
        }
    }

    var mouthOpen by remember { mutableStateOf(false) }
    LaunchedEffect(talkTokenSequence) {
        if (isStreamingTalking && talkTokenSequence > 0) {
            mouthOpen = true
            delay(75L)
            mouthOpen = false
        }
    }

    val waveRotation = remember { Animatable(0f) }
    LaunchedEffect(showLaunchGreeting, reduceMotion) {
        if (!showLaunchGreeting || reduceMotion) {
            waveRotation.snapTo(0f)
        } else {
            repeat(2) {
                waveRotation.animateTo(16f, tween(260))
                waveRotation.animateTo(0f, tween(260))
                waveRotation.animateTo(-10f, tween(260))
                waveRotation.animateTo(0f, tween(260))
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
                            stageColor,
                            stageColor.copy(alpha = 0.88f)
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
                val baseRadius = size.width * 0.35f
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

        // Character portrait stays anchored to the bottom of the stage.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxHeight()
                .aspectRatio(1f)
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
            val characterEngines = if (engine == AiEngine.GROUP) {
                AiEngine.individualEngines
            } else {
                listOf(engine)
            }
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(if (engine == AiEngine.GROUP) 2.dp else 0.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                characterEngines.forEach { characterEngine ->
                    val active = engine != AiEngine.GROUP || characterEngine == activeSpeakingEngine
                    val isHappy = active &&
                        (baseExpression == CharacterExpression.HAPPY ||
                            !tapReactionText.isNullOrBlank() ||
                            !shareGreetingText.isNullOrBlank())
                    val eyesDrawable = when {
                        active && isBlinking -> R.drawable.char_eyes_blink
                        active && gazeRight -> R.drawable.char_eyes_gaze_right
                        else -> R.drawable.char_eyes_front
                    }
                    val mouthDrawable = when {
                        !active -> R.drawable.char_mouth_neutral
                        isHappy -> R.drawable.char_mouth_happy
                        baseExpression == CharacterExpression.ERROR -> R.drawable.char_mouth_error
                        isStreamingTalking && mouthOpen -> R.drawable.char_mouth_talk_open
                        isStreamingTalking -> R.drawable.char_mouth_talk_closed
                        baseExpression == CharacterExpression.THINKING ||
                            baseExpression == CharacterExpression.WAITING ||
                            isVoiceListening -> R.drawable.char_mouth_thoughtful
                        else -> R.drawable.char_mouth_neutral
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Image(
                            painter = painterResource(characterBodyDrawable(characterEngine)),
                            contentDescription = if (active) characterDescription else null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(R.drawable.char_face_mask),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(eyesDrawable),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(mouthDrawable),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(R.drawable.char_hands_rest),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (showLaunchGreeting && active && !reduceMotion) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        rotationZ = waveRotation.value
                                        transformOrigin = TransformOrigin(0.76f, 0.73f)
                                    }
                            ) {
                                Image(
                                    painter = painterResource(waveArmDrawable(characterEngine)),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Image(
                                    painter = painterResource(R.drawable.char_hands_wave_hand_a),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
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

private fun characterBodyDrawable(engine: AiEngine): Int = when (engine) {
    AiEngine.GEMINI -> R.drawable.char_gemini_idle
    AiEngine.GROQ -> R.drawable.char_groq_idle
    AiEngine.OPENROUTER -> R.drawable.char_openrouter_idle
    AiEngine.NVIDIA_NEMOTRON -> R.drawable.char_nemotron_idle
    AiEngine.GROUP -> R.drawable.char_gemini_idle
}

private fun waveArmDrawable(engine: AiEngine): Int = when (engine) {
    AiEngine.GEMINI -> R.drawable.char_hands_wave_gemini
    AiEngine.GROQ -> R.drawable.char_hands_wave_groq
    AiEngine.OPENROUTER -> R.drawable.char_hands_wave_openrouter
    AiEngine.NVIDIA_NEMOTRON -> R.drawable.char_hands_wave_a
    AiEngine.GROUP -> R.drawable.char_hands_wave_gemini
}
