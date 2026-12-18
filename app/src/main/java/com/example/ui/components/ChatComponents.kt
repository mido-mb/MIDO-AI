package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ConversationSummary
import com.example.data.local.MessageEntity
import com.example.data.model.AiEngine
import com.example.data.model.ChatErrorType
import com.example.data.model.ChatMode
import com.example.data.model.EngineActivity
import com.example.data.repository.ChatRepository
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.LocalMidoPalette
import com.example.ui.theme.NavySurface1
import com.example.ui.theme.NavySurface2
import com.example.ui.theme.NavyText
import java.io.File
import java.util.Locale

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EngineSwitcherStrip(
    selectedEngine: AiEngine,
    onEngineSelected: (AiEngine) -> Unit,
    modifier: Modifier = Modifier,
    swipeDragOffsetPx: Float = 0f,
    maxSwipeDragPx: Float = 380f
) {
    val palette = LocalMidoPalette.current
    val view = LocalView.current
    val layoutDirection = LocalLayoutDirection.current
    val engines = AiEngine.selectableEngines

    var innerWidthPx by remember { mutableStateOf(0f) }
    var innerHeightPx by remember { mutableStateOf(0f) }
    val tabBounds = remember { androidx.compose.runtime.mutableStateMapOf<AiEngine, Pair<Float, Float>>() }

    val selectedIndex = engines.indexOf(selectedEngine).coerceAtLeast(0)
    val selectedBounds = tabBounds[selectedEngine]

    val dragFraction = if (maxSwipeDragPx > 0f) {
        (swipeDragOffsetPx / maxSwipeDragPx).coerceIn(-1f, 1f)
    } else {
        0f
    }

    // Physical drag direction -> neighbor in exact same screen direction
    val visualDirectionSign = when {
        dragFraction > 0.005f -> 1
        dragFraction < -0.005f -> -1
        else -> 0
    }
    val neighborEngine = if (visualDirectionSign != 0) {
        val indexDelta = if (layoutDirection == LayoutDirection.Rtl) -visualDirectionSign else visualDirectionSign
        engines.getOrNull(selectedIndex + indexDelta)
    } else {
        null
    }
    val neighborBounds = neighborEngine?.let { tabBounds[it] }

    val (rawTargetX, rawTargetWidth) = if (selectedBounds != null) {
        val (curX, curW) = selectedBounds
        if (neighborBounds != null && dragFraction != 0f) {
            val t = abs(dragFraction).coerceIn(0f, 1f)
            val targetX = curX + (neighborBounds.first - curX) * t
            val targetW = curW + (neighborBounds.second - curW) * t
            targetX to targetW
        } else if (dragFraction != 0f) {
            // Edge bounce strictly clamped inside strip bounds
            val edgeNudge = dragFraction * (curW * 0.12f)
            (curX + edgeNudge) to curW
        } else {
            curX to curW
        }
    } else {
        0f to 0f
    }

    val maxX = (innerWidthPx - rawTargetWidth).coerceAtLeast(0f)
    val clampedTargetX = rawTargetX.coerceIn(0f, maxX)

    val isDragging = abs(swipeDragOffsetPx) > 1f
    val animatedX by animateFloatAsState(
        targetValue = clampedTargetX,
        animationSpec = if (isDragging) tween(durationMillis = 16) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_bubble_x"
    )
    val animatedW by animateFloatAsState(
        targetValue = rawTargetWidth,
        animationSpec = if (isDragging) tween(durationMillis = 16) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_bubble_w"
    )
    val density = LocalDensity.current
    val finalBubbleX = animatedX.coerceIn(0f, (innerWidthPx - animatedW).coerceAtLeast(0f))
    val activeAccentColor = if (neighborEngine != null && abs(dragFraction) > 0.55f) {
        neighborEngine.stageColor
    } else {
        selectedEngine.stageColor
    }
    val bubbleAccentFill = if (activeAccentColor == Color(0xFF1E293B)) {
        Color(0xFF6366F1)
    } else {
        activeAccentColor
    }

    Surface(
        color = palette.surface1,
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(1.dp, palette.outlinePrimary.copy(alpha = 0.72f)),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50.dp))
            .testTag("engine_switcher_bar")
    ) {
        // Shared coordinate space: bubble and tabs both live directly inside this padded Box.
        // Using absoluteOffset prevents RTL mirroring because positionInParent().x is physical LTR.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .heightIn(min = 40.dp)
                .onGloballyPositioned { coords ->
                    innerWidthPx = coords.size.width.toFloat()
                    innerHeightPx = coords.size.height.toFloat()
                }
        ) {
            if (animatedW > 4f && innerHeightPx > 4f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .absoluteOffset { IntOffset(finalBubbleX.roundToInt(), 0) }
                        .width(with(density) { animatedW.toDp() })
                        .height(with(density) { innerHeightPx.toDp() })
                        .clip(RoundedCornerShape(50.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    bubbleAccentFill.copy(alpha = 0.42f),
                                    bubbleAccentFill.copy(alpha = 0.24f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.45f),
                                    bubbleAccentFill.copy(alpha = 0.85f)
                                )
                            ),
                            shape = RoundedCornerShape(50.dp)
                        )
                        .testTag("engine_glass_bubble")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                engines.forEach { engine ->
                    val isSelected = engine == selectedEngine
                    val contentColor = if (isSelected) Color.White else palette.textSecondary
                    val dotColor = if (engine == AiEngine.OPENROUTER) Color(0xFF818CF8) else engine.stageColor
                    val tabWeight = when (engine) {
                        AiEngine.OPENROUTER -> 1.35f
                        AiEngine.NVIDIA_NEMOTRON -> 1.18f
                        AiEngine.GEMINI -> 0.98f
                        AiEngine.GROQ -> 0.82f
                        AiEngine.GROUP -> 0.96f
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(tabWeight)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50.dp))
                            .onGloballyPositioned { coords ->
                                tabBounds[engine] = coords.positionInParent().x to coords.size.width.toFloat()
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onEngineSelected(engine)
                            }
                            .testTag("engine_tab_${engine.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (engine == AiEngine.GROUP) {
                                Icon(
                                    imageVector = Icons.Outlined.Groups,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else dotColor)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = if (engine == AiEngine.GROUP) "جماعي" else engine.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.5.sp
                                ),
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GroupChatControlPanel(
    roundInfo: String?,
    // A discussion is running. Background tasks deliberately don't count
    // here: they have their own lines and stop buttons below, and they
    // shouldn't block a summary or another round.
    isStreaming: Boolean,
    onStopRound: () -> Unit,
    onRequestSummary: () -> Unit,
    onAskEngineDirectly: (AiEngine) -> Unit,
    modifier: Modifier = Modifier,
    engineActivities: Map<AiEngine, EngineActivity> = emptyMap(),
    canContinueDiscussion: Boolean = false,
    onContinueDiscussion: () -> Unit = {},
    onStopEngine: (AiEngine) -> Unit = {}
) {
    val palette = LocalMidoPalette.current
    var showHonestyInfo by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = palette.surface2,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.outlineSecondary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF6366F1))
                        )
                        Text(
                            text = roundInfo ?: "محادثة جماعية • تتناوب المحركات على نفس الموضوع",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { showHonestyInfo = !showHonestyInfo }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "توضيح",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AiEngine.individualEngines.forEach { engine ->
                        val busy = engineActivities[engine]?.busy == true
                        OutlinedButton(
                            onClick = { onAskEngineDirectly(engine) },
                            enabled = !busy,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, engine.stageColor.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 3.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .testTag("group_rect_${engine.id}")
                        ) {
                            Text(
                                text = if (busy) {
                                    "مشغول\n${engine.displayName}"
                                } else {
                                    "اسأل\n${engine.displayName}"
                                },
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }

                // Who's busy doing what, with a stop that cancels only that
                // engine. A task keeps its line here while the others discuss.
                AiEngine.individualEngines.forEach { engine ->
                    val activity = engineActivities[engine]
                    if (activity != null && activity.busy) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(engine.stageColor)
                            )
                            Text(
                                text = "${engine.displayName}: ${activity.label ?: "يخدم…"}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = palette.textPrimary,
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onStopEngine(engine) },
                                modifier = Modifier.testTag("stop_engine_${engine.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = "أوقف ${engine.displayName}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Controls row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isStreaming) {
                        Button(
                            onClick = onStopRound,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                        ) {
                            Icon(Icons.Outlined.Stop, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إيقاف الجولة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // One press, exactly one more round, then it stops on its
                    // own. Nothing here loops automatically, because four
                    // calls a round is real money on free quotas.
                    OutlinedButton(
                        onClick = onContinueDiscussion,
                        enabled = canContinueDiscussion,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue),
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 34.dp)
                            .testTag("continue_discussion_button")
                    ) {
                        Icon(Icons.Outlined.Groups, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("كملو النقاش", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onRequestSummary,
                        enabled = !isStreaming,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue),
                        border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 34.dp)
                    ) {
                        Icon(Icons.Outlined.Summarize, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ملخص متفق عليه", fontSize = 11.sp)
                    }
                }

                // Honesty disclaimer info
                AnimatedVisibility(visible = showHonestyInfo) {
                    Text(
                        text = "توضيح: Nano in Muse لا يملك API عاماً وليس في المجموعة حرفياً — شخصية MIDO AI تستضيف المحادثة والمحركات الأربعة (Gemini، Groq، OpenRouter، Nemotron) تتناوب الردود.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        ),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ChatMessageItem(
    message: MessageEntity,
    reduceMotion: Boolean,
    isGroupChat: Boolean = false,
    onRetry: (MessageEntity) -> Unit,
    onAskEngineDirectly: (AiEngine) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 12.dp.toPx() }
    val animProgress = remember(message.id) { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(message.id, reduceMotion) {
        if (reduceMotion) {
            animProgress.snapTo(1f)
        } else if (animProgress.value < 1f) {
            animProgress.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }
    }

    val modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
            alpha = animProgress.value
            translationY = (1f - animProgress.value) * slideOffsetPx
        }

    when (message.role) {
        ChatRepository.ROLE_USER -> UserMessageBubble(message = message, modifier = modifier)
        ChatRepository.ROLE_MODEL -> AssistantMessageBubble(
            message = message,
            isGroupChat = isGroupChat,
            onAskDirectly = { engine -> onAskEngineDirectly(engine) },
            modifier = modifier
        )
        else -> ErrorMessageCard(
            message = message,
            onRetry = { onRetry(message) },
            onOpenSettings = onOpenSettings,
            modifier = modifier
        )
    }
}

@Composable
private fun UserMessageBubble(
    message: MessageEntity,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomEnd = 20.dp,
        bottomStart = 6.dp
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        Surface(
            color = BrandBlue,
            contentColor = NavyText,
            shape = shape,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!message.imagePath.isNullOrBlank()) {
                    val attachment = File(message.imagePath)
                    if (attachment.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp")) {
                        AsyncImage(
                            model = attachment,
                            contentDescription = "صورة مرفقة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Text(
                            text = "📎 ${attachment.extension.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NavyText
                        )
                    }
                }
                if (message.content.isNotBlank()) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = NavyText,
                            fontWeight = FontWeight.Medium,
                            textDirection = TextDirection.ContentOrRtl
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    message: MessageEntity,
    isGroupChat: Boolean,
    onAskDirectly: (AiEngine) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMidoPalette.current
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomEnd = 6.dp,
        bottomStart = 20.dp
    )
    val engine = message.engine?.let { AiEngine.fromId(it) } ?: AiEngine.GEMINI
    val engineBadgeColor = when (engine) {
        AiEngine.GEMINI -> BrandBlue
        AiEngine.GROQ -> Color(0xFFF05138)
        AiEngine.OPENROUTER -> Color(0xFF818CF8)
        AiEngine.NVIDIA_NEMOTRON -> Color(0xFF76B900)
        AiEngine.GROUP -> Color(0xFF6366F1)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            color = NavySurface1,
            contentColor = palette.textPrimary,
            shape = shape,
            border = BorderStroke(1.dp, engineBadgeColor.copy(alpha = 0.40f)),
            modifier = Modifier.widthIn(max = 340.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                // Engine header badge with colored dot
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(engineBadgeColor)
                        )
                        Text(
                            text = engine.displayName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = engineBadgeColor,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    if (isGroupChat && engine.isSingleEngine) {
                        Surface(
                            color = palette.surface2,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .clickable { onAskDirectly(engine) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.QuestionAnswer, null, tint = palette.textSecondary, modifier = Modifier.size(11.dp))
                                Text("اسأل مباشرة", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, color = palette.textSecondary))
                            }
                        }
                    }
                }

                if (message.isStreaming && message.content.isBlank()) {
                    TypingDotsIndicator(engineBadgeColor)
                } else {
                    MarkdownMessageText(
                        markdown = message.content,
                        textColor = palette.textPrimary
                    )
                    if (message.isStreaming) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TypingDotsIndicator(engineBadgeColor)
                    }
                }
            }
        }
    }
}

@Composable
fun TypingDotsIndicator(
    accentColor: Color = BrandBlue,
    modifier: Modifier = Modifier
) {
    val palette = LocalMidoPalette.current
    val transition = rememberInfiniteTransition(label = "dots")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = (dotAlpha + index * 0.2f).coerceIn(0.3f, 1f)))
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "يكتب الآن...",
            style = MaterialTheme.typography.bodySmall.copy(
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        )
    }
}

@Composable
private fun ErrorMessageCard(
    message: MessageEntity,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMidoPalette.current
    val errorType = ChatErrorType.fromName(message.errorType) ?: ChatErrorType.API_ERROR
    val icon = when (errorType) {
        ChatErrorType.NO_NETWORK -> Icons.Outlined.WifiOff
        ChatErrorType.QUOTA_EXCEEDED -> Icons.Outlined.HourglassTop
        ChatErrorType.NO_KEY, ChatErrorType.INVALID_KEY -> Icons.Outlined.Key
        ChatErrorType.API_ERROR -> Icons.Outlined.ErrorOutline
    }
    val title = when (errorType) {
        ChatErrorType.NO_NETWORK -> "لا يوجد اتصال بالإنترنت"
        ChatErrorType.QUOTA_EXCEEDED -> "تم تجاوز حد الاستخدام"
        ChatErrorType.NO_KEY -> "مفتاح المحرك غير متوفر"
        ChatErrorType.INVALID_KEY -> "مفتاح غير صالح"
        ChatErrorType.API_ERROR -> "ملاحظة المحرك"
    }

    Surface(
        color = palette.errorSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.errorBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 15.sp
                    )
                )
            }

            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = palette.textPrimary,
                    fontSize = 13.sp
                )
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (message.failedPrompt != null) {
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("retry_error_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إعادة المحاولة", fontSize = 12.sp)
                    }
                }

                if (errorType == ChatErrorType.NO_KEY || errorType == ChatErrorType.INVALID_KEY) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("error_open_settings_button")
                    ) {
                        Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("الإعدادات", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyChatState(
    engine: AiEngine,
    activeMode: ChatMode,
    hasApiKey: Boolean,
    onSelectMode: (ChatMode) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMidoPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "أهلاً! أنا MIDO AI",
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 24.sp),
                color = palette.textPrimary
            )
            Text(
                text = if (engine == AiEngine.GROUP) {
                    "نمط المحادثة الجماعية: Gemini و Groq و OpenRouter و Nemotron يتناوبون الردود."
                } else {
                    "مساعدك البرمجي والذكي باللغة العربية. اختر الأسلوب وابدأ المحادثة."
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        // 3 Mode Chips (سريع / متوازن / عميق) with checkmark
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ChatMode.entries.forEach { mode ->
                val selected = mode == activeMode
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (selected) BrandBlue else palette.surface1,
                    contentColor = if (selected) NavyText else palette.textPrimary,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) BrandBlue else palette.outlineSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .clickable { onSelectMode(mode) }
                        .testTag("mode_chip_${mode.name.lowercase(Locale.US)}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                tint = NavyText,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = mode.labelAr,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (selected) NavyText else palette.textPrimary
                            )
                        )
                    }
                }
            }
        }

        // 2x2 Grid of Starter Suggestions
        val suggestions = if (engine == AiEngine.GROUP) {
            listOf(
                "قارنوا بين Jetpack Compose و Flutter",
                "ناقشوا أفضل بنية لتطبيق أندرويد",
                "اقترحوا خطة مشروع برمجي متكامل",
                "راجعوا كود خوارزمية ذكية"
            )
        } else {
            listOf(
                "شرح مفهوم برمجي",
                "تصحيح ثغرة في الكود",
                "صياغة خوارزمية سريعة",
                "نصيحة تقنية ذكية"
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SuggestionCard(
                    text = suggestions[0],
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestionClick(suggestions[0]) }
                )
                SuggestionCard(
                    text = suggestions[1],
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestionClick(suggestions[1]) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SuggestionCard(
                    text = suggestions[2],
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestionClick(suggestions[2]) }
                )
                SuggestionCard(
                    text = suggestions[3],
                    modifier = Modifier.weight(1f),
                    onClick = { onSuggestionClick(suggestions[3]) }
                )
            }
        }

        if (!hasApiKey && engine.isSingleEngine) {
            Surface(
                color = palette.surface2,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, palette.outlineSecondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(engine.stageColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            tint = engine.stageColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "أضف مفتاح ${engine.displayName} للبدء",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Text(
                            text = "احصل عليه مجاناً من ${engine.keyConsoleName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = engine.stageColor,
                            contentColor = if (engine == AiEngine.GEMINI) NavyText else Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("empty_setup_key_button")
                    ) {
                        Text("إعداد")
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalMidoPalette.current
    Surface(
        color = palette.surface1,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, palette.outlineSecondary),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ChatComposer(
    text: String,
    pendingImagePath: String?,
    isStreaming: Boolean,
    isVoiceListening: Boolean = false,
    reduceMotion: Boolean,
    onTextChanged: (String) -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit = {},
    onToggleVoiceInput: () -> Unit = {},
    onRemoveImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    engineActivities: Map<AiEngine, EngineActivity> = emptyMap(),
    // Null hides the task chips entirely, which is how the composer looked
    // before per-engine tasks existed.
    onAssignTask: ((AiEngine) -> Unit)? = null
) {
    val palette = LocalMidoPalette.current
    val view = LocalView.current
    val sendInteractionSource = remember { MutableInteractionSource() }
    val isPressed by sendInteractionSource.collectIsPressedAsState()

    val sendScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.92f else 1.0f,
        animationSpec = tween(durationMillis = 90),
        label = "send_press_scale"
    )

    var isFocused by remember { mutableStateOf(false) }
    val canSend = text.isNotBlank() || pendingImagePath != null
    val borderColor = when {
        isVoiceListening -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        isFocused || canSend -> BrandBlue.copy(alpha = 0.65f)
        else -> palette.outlinePrimary.copy(alpha = 0.7f)
    }

    Surface(
        color = palette.surface1,
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(if (isFocused || isVoiceListening) 1.5.dp else 1.dp, borderColor),
        shadowElevation = 4.dp,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Attachment preview tray
            AnimatedVisibility(visible = !pendingImagePath.isNullOrBlank()) {
                pendingImagePath?.let { path ->
                    val attachment = File(path)
                    Surface(
                        color = palette.surface2.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, palette.outlineSecondary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (attachment.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp")) {
                                AsyncImage(
                                    model = attachment,
                                    contentDescription = "معاينة الصورة المرفقة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, palette.outlineSecondary, RoundedCornerShape(10.dp))
                                )
                            } else {
                                Surface(
                                    color = BrandBlue.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = attachment.extension.uppercase().take(4),
                                            color = BrandBlue,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = attachment.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "مرفق جاهز للإرسال",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = palette.textSecondary
                                )
                            }
                            IconButton(
                                onClick = onRemoveImage,
                                modifier = Modifier.testTag("remove_image_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_remove_image),
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Full-width spacious text input area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                contentAlignment = Alignment.TopStart
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = if (isVoiceListening) "جارٍ الاستماع… تحدث الآن" else "اكتب رسالتك أو سؤالك لـ MIDO AI...",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = if (isVoiceListening) MaterialTheme.colorScheme.error else palette.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = onTextChanged,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        lineHeight = 22.sp,
                        textDirection = TextDirection.ContentOrRtl
                    ),
                    cursorBrush = SolidColor(BrandBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag("composer_input")
                )
            }

            // Organized optional background-task routing chips
            val assignTask = onAssignTask
            AnimatedVisibility(visible = assignTask != null && canSend) {
                if (assignTask != null) {
                    val hasAttachment = !pendingImagePath.isNullOrBlank()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (hasAttachment) {
                                "أو أرسلها كمهمة (الملفات والصور مدعومة عبر Gemini فقط):"
                            } else {
                                "أو وجّهها كمهمة في الخلفية:"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiEngine.individualEngines.forEach { engine ->
                                val busy = engineActivities[engine]?.busy == true
                                val fileBlocked = hasAttachment && engine != AiEngine.GEMINI
                                val enabled = !busy && !fileBlocked
                                val accent = if (engine == AiEngine.OPENROUTER) Color(0xFF818CF8) else engine.stageColor
                                Surface(
                                    color = if (enabled) palette.surface2 else palette.surface2.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(50.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (enabled) accent.copy(alpha = 0.55f) else palette.outlineSecondary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(50.dp))
                                        .clickable(enabled = enabled) { assignTask(engine) }
                                        .testTag("assign_task_${engine.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (enabled) accent else palette.textTertiary)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (busy) "مشغول" else engine.displayName,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = if (enabled) palette.textPrimary else palette.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                color = palette.outlineSecondary.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            // Clean bottom action toolbar: tools on start, send/stop on end
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPickImage,
                    modifier = Modifier.testTag("attach_image_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.surface2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = stringResource(R.string.cd_attach_image),
                            tint = BrandBlue,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onPickFile,
                    modifier = Modifier.testTag("attach_file_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.surface2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = "إرفاق ملف أو PDF",
                            tint = BrandBlue,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleVoiceInput,
                    modifier = Modifier.testTag("voice_input_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (isVoiceListening) MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                                else palette.surface2
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = if (isVoiceListening) "إيقاف الاستماع" else "إدخال صوتي",
                            tint = if (isVoiceListening) MaterialTheme.colorScheme.error else BrandBlue,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isStreaming) {
                    IconButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onStop()
                        },
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = sendScale
                                scaleY = sendScale
                            }
                            .testTag("stop_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = stringResource(R.string.cd_stop_streaming),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        if (canSend) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSend()
                        }
                    },
                    enabled = canSend,
                    interactionSource = sendInteractionSource,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = sendScale
                            scaleY = sendScale
                        }
                        .testTag("send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (canSend) BrandBlue else palette.surface2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (canSend) NavyText else palette.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationRow(
    summary: ConversationSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalMidoPalette.current
    val mode = ChatMode.fromName(summary.modeName)
    val engine = AiEngine.fromId(summary.engine)
    val countFormatted = String.format(Locale.US, "%d", summary.messageCount)

    Surface(
        color = if (selected) palette.surface2 else palette.surface1,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) BrandBlue else palette.outlineSecondary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("conversation_item_${summary.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (engine == AiEngine.GROUP) "محادثة جماعية" else engine.displayName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = engine.stageColor
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                    Text(
                        text = mode.labelAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                    Text(
                        text = "$countFormatted رسائل",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textTertiary
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_conversation_${summary.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_conversation),
                    tint = palette.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
