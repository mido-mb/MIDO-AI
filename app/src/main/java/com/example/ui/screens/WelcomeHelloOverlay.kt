package com.example.ui.screens

import android.graphics.Matrix
import android.graphics.PathMeasure
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrandBlue
import kotlinx.coroutines.delay

@Composable
fun WelcomeHelloOverlay(
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val writeProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }
    var dismissed by remember { mutableStateOf(false) }
    var showStudioLogo by remember { mutableStateOf(true) }

    LaunchedEffect(reduceMotion) {
        // MIDO STUDIO startup logo first, then the hello welcome.
        delay(if (reduceMotion) 500L else 1200L)
        showStudioLogo = false
        if (reduceMotion) {
            delay(500L)
        } else {
            writeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1350, easing = FastOutSlowInEasing)
            )
            delay(450L)
        }
        if (!dismissed) {
            overlayAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320))
            if (!dismissed) {
                dismissed = true
                onDismiss()
            }
        }
    }

    val rawHelloPath = remember { buildCursiveHelloAndroidPath() }

    if (showStudioLogo) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.White)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (!dismissed) {
                        dismissed = true
                        onDismiss()
                    }
                }
                .testTag("mido_studio_splash"),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.mido_studio_logo),
                contentDescription = "MIDO STUDIO",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
                    .aspectRatio(1f)
                    .padding(32.dp)
            )
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(Color(0xFF89D3F8))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!dismissed) {
                    dismissed = true
                    onDismiss()
                }
            }
            .testTag("welcome_hello_overlay")
    ) {
        // Soft stage glow behind character and script
        Canvas(modifier = Modifier.fillMaxSize()) {
            val glowCenter = Offset(size.width * 0.5f, size.height * 0.52f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = glowCenter,
                    radius = size.width * 0.72f
                ),
                center = glowCenter,
                radius = size.width * 0.72f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.45f))

            // iPhone-style continuous handwritten "hello" in LTR above the character
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .height(130.dp)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("welcome_hello_script_canvas")
                    ) {
                        val vbWidth = 340f
                        val vbHeight = 120f
                        val scale = minOf(size.width / vbWidth, size.height / vbHeight)
                        val dx = (size.width - vbWidth * scale) / 2f
                        val dy = (size.height - vbHeight * scale) / 2f

                        val scaledPath = android.graphics.Path(rawHelloPath).apply {
                            val matrix = Matrix().apply {
                                postScale(scale, scale)
                                postTranslate(dx, dy)
                            }
                            transform(matrix)
                        }

                        val measure = PathMeasure(scaledPath, false)
                        val totalLength = measure.length
                        val activePath = android.graphics.Path()
                        val currentLen = (totalLength * writeProgress.value).coerceIn(0f, totalLength)
                        measure.getSegment(0f, currentLen, activePath, true)

                        val composePath = activePath.asComposePath()
                        val strokeWidthPx = (5.5f * scale).coerceIn(4f, 16f)

                        // Soft sky-depth halo stroke for crisp contrast on light blue
                        drawPath(
                            path = composePath,
                            color = Color(0xFF0A5E8A).copy(alpha = 0.22f),
                            style = Stroke(
                                width = strokeWidthPx * 2.1f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        // Crisp white handwriting stroke
                        drawPath(
                            path = composePath,
                            color = Color.White,
                            style = Stroke(
                                width = strokeWidthPx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // Pen-tip highlight while actively drawing
                        if (writeProgress.value in 0.02f..0.985f && totalLength > 0f) {
                            val pos = FloatArray(2)
                            measure.getPosTan(currentLen, pos, null)
                            drawCircle(
                                color = Color.White,
                                radius = strokeWidthPx * 0.72f,
                                center = Offset(pos[0], pos[1])
                            )
                        }
                    }
                }
            }

            Text(
                text = "اضغط في أي مكان للمتابعة",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color(0xFF07324D).copy(alpha = 0.72f),
                    fontSize = 12.sp
                )
            )

            Spacer(modifier = Modifier.weight(0.25f))

            // Character sits anchored flush at the bottom edge with seamless light-blue blending
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.4f),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .aspectRatio(1f, matchHeightConstraintsFirst = true),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_welcome_hero),
                        contentDescription = stringResource(R.string.cd_character_stage),
                        alignment = Alignment.BottomCenter,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("welcome_hello_character")
                    )
                    // Subtle edge-fade scrims ensure zero seam against the #89D3F8 canvas on any aspect ratio
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF89D3F8), Color.Transparent)
                                )
                            )
                    )
                }
            }
        }
    }
}

private fun buildCursiveHelloAndroidPath(): android.graphics.Path {
    return android.graphics.Path().apply {
        // Continuous single-stroke cursive "hello" in a 340x120 viewBox
        // 'h' lead-in -> tall ascender loop -> arch down to baseline -> exit
        moveTo(26f, 84f)
        cubicTo(46f, 70f, 66f, 34f, 64f, 18f)
        cubicTo(62f, 8f, 48f, 14f, 48f, 34f)
        cubicTo(48f, 54f, 44f, 84f, 42f, 94f)
        cubicTo(48f, 76f, 62f, 54f, 76f, 56f)
        cubicTo(88f, 58f, 82f, 86f, 94f, 92f)
        cubicTo(106f, 96f, 120f, 82f, 130f, 70f)

        // 'e' loop
        cubicTo(142f, 56f, 136f, 46f, 122f, 50f)
        cubicTo(108f, 54f, 108f, 86f, 124f, 92f)
        cubicTo(142f, 96f, 162f, 78f, 178f, 50f)

        // First 'l' tall loop
        cubicTo(192f, 26f, 192f, 10f, 180f, 12f)
        cubicTo(166f, 14f, 162f, 76f, 176f, 90f)
        cubicTo(188f, 100f, 208f, 82f, 222f, 52f)

        // Second 'l' tall loop
        cubicTo(236f, 26f, 236f, 10f, 224f, 12f)
        cubicTo(210f, 14f, 206f, 76f, 220f, 90f)
        cubicTo(232f, 100f, 250f, 82f, 264f, 64f)

        // 'o' oval loop + graceful upward flourish
        cubicTo(276f, 50f, 294f, 48f, 300f, 62f)
        cubicTo(306f, 78f, 290f, 96f, 272f, 92f)
        cubicTo(256f, 88f, 258f, 54f, 276f, 50f)
        cubicTo(292f, 48f, 296f, 72f, 318f, 66f)
    }
}
