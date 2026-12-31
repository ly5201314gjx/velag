package com.example.liquidsurf.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidsurf.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** What the launch screen waits for. */
object Startup {
    /** True once the launch screen has drawn: the system splash may hand over to it. */
    @Volatile var overlayDrawn = false
    /** True once the browser UI is on screen behind the launch screen. */
    @Volatile var browserReady = false
    /** True once the launch screen has left (also when it never showed). */
    @Volatile var splashGone = false
}

/**
 * The launch screen, built around the velag bird mark: it springs in with an iOS-style overshoot, floats on a
 * breathing cyan/blue liquid glow while a ring fills around it, then drifts toward you as the browser fades in
 * behind. Never waits more than a moment; a tap skips.
 */
@Composable
fun LaunchOverlay(onFinished: () -> Unit) {
    val dark = isSystemInDarkTheme()
    val bg = if (dark) Color(0xFF05090F) else Color(0xFFF3F8FF)
    val cyan = Color(0xFF2EE6D6)
    val blue = Color(0xFF1E6BFF)
    val textCol = if (dark) Color.White else Color(0xFF16222E)
    var progress by remember { mutableFloatStateOf(0f) }
    val shown = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    var skip by remember { mutableStateOf(false) }

    // Springy entrance: deliberately under-damped so the icon overshoots and settles like liquid glass.
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 230f)) }
    LaunchedEffect(Unit) { Startup.overlayDrawn = true }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        // Steps: the UI is composed (60%), a minimum beat so the animation reads (100%). Never longer than 2.5 s.
        withTimeoutOrNull(2_500) {
            while (!Startup.browserReady && !skip) delay(30)
            progress = 0.6f
            while (System.currentTimeMillis() - start < 900 && !skip) delay(30)
        }
        progress = 1f
        sweep.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        exit.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        Startup.splashGone = true
        onFinished()
    }
    // Between steps the ring keeps creeping forward a little, so it never looks frozen.
    LaunchedEffect(progress) {
        if (progress >= 1f) return@LaunchedEffect
        sweep.animateTo(progress, tween(520, easing = FastOutSlowInEasing))
        while (sweep.value < progress + 0.1f) sweep.animateTo(sweep.value + 0.015f, tween(420, easing = LinearEasing))
    }
    val glow = rememberInfiniteTransition(label = "glow")
    val pulse by glow.animateFloat(0.84f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val spin by glow.animateFloat(0f, 360f, infiniteRepeatable(tween(5200, easing = LinearEasing)), label = "spin")

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f - exit.value }
            .background(bg)
            .pointerInput(Unit) { detectTapGestures { skip = true } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
                // Breathing cyan/blue liquid halo behind the bird.
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val s = (0.55f + 0.45f * shown.value.coerceIn(0f, 1f)) * (0.9f + 0.1f * pulse)
                            scaleX = s; scaleY = s
                            alpha = (0.85f * shown.value.coerceIn(0f, 1f) * (1f - exit.value)).coerceIn(0f, 1f)
                        }
                        .drawBehind {
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(cyan.copy(alpha = 0.42f), blue.copy(alpha = 0.20f), Color.Transparent),
                                    center = center, radius = size.minDimension * 0.5f,
                                ),
                                radius = size.minDimension * 0.5f,
                            )
                        },
                )
                // Ring that fills around the mark as the browser comes up.
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    val r = size.minDimension * 0.5f - 8.dp.toPx()
                    drawCircle(cyan.copy(alpha = 0.14f), radius = r, style = Stroke(stroke))
                    val sweepAngle = 360f * sweep.value.coerceIn(0f, 1f)
                    if (sweepAngle > 0.5f) {
                        drawArc(
                            Brush.sweepGradient(listOf(cyan, blue, cyan), center),
                            startAngle = -90f + spin, sweepAngle = sweepAngle, useCenter = false,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                }
                Image(
                    painterResource(R.drawable.velag_logo), null,
                    Modifier.size(118.dp).graphicsLayer {
                        val pop = shown.value
                        val zoom = 1f + exit.value * 1.8f
                        val breathe = if (progress < 1f) pulse else 1f
                        scaleX = pop * zoom * (0.97f + 0.03f * breathe)
                        scaleY = pop * zoom * (0.97f + 0.03f * breathe)
                        rotationZ = (1f - pop.coerceIn(0f, 1.15f)) * -8f
                        alpha = pop.coerceIn(0f, 1f) * (1f - exit.value)
                    },
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "velag（浏览器）",
                fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
                color = textCol.copy(alpha = 0.72f * shown.value.coerceIn(0f, 1f) * (1f - exit.value)),
            )
        }
    }
}
