package com.freshstock.pos.ui.screens

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.R
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    isAppReady: Boolean,
    onSplashComplete: () -> Unit
) {
    val logoScale = remember { Animatable(0.84f) }
    val contentAlpha = remember { Animatable(0f) }
    val uriHandler = LocalUriHandler.current

    val infiniteTransition = rememberInfiniteTransition(label = "splashCircleLoader")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringRotation"
    )
    val ringSweep by infiniteTransition.animateFloat(
        initialValue = 110f,
        targetValue = 285f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringSweep"
    )
    // Cycle loading circle colors: Dark Blue -> Meat Red -> Dark Green -> Dark Blue
    val ringColor by infiniteTransition.animateColor(
        initialValue = FreshStockColors.NavyDark,
        targetValue = FreshStockColors.NavyDark,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2700
                FreshStockColors.NavyDark at 0
                FreshStockColors.BrandBurgundy at 900
                FreshStockColors.GreenPrimary at 1800
                FreshStockColors.NavyDark at 2700
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "ringColor"
    )

    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    LaunchedEffect(Unit) {
        contentAlpha.animateTo(1f, animationSpec = tween(durationMillis = 500))
    }

    LaunchedEffect(isAppReady) {
        delay(2200L)
        while (!isAppReady) {
            delay(100L)
        }
        onSplashComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        FreshStockColors.BrandCream,
                        FreshStockColors.BackdropStart,
                        FreshStockColors.BackdropEnd
                    )
                )
            )
            .padding(32.dp)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(contentAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Circular FreshStock Logo inside animated color-cycling loading circle
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .scale(logoScale.value),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    drawCircle(
                        color = ringColor.copy(alpha = 0.14f),
                        style = Stroke(width = strokePx)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = ringRotation,
                        sweepAngle = ringSweep,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = FreshStockColors.BrandCream,
                    shadowElevation = 8.dp,
                    border = BorderStroke(2.dp, Color.White),
                    modifier = Modifier.size(196.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.freshstock_logo),
                        contentDescription = "FreshStock Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.clickable {
                    runCatching { uriHandler.openUri("https://avail.co.zw") }
                }
            ) {
                Text(
                    text = "Powered by Avail Technologies",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = FreshStockColors.NavyDark
                )

                Surface(
                    color = Color.White,
                    shape = ContinuousRoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    shadowElevation = 2.dp
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avail_logo),
                        contentDescription = "Avail Technologies Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .width(148.dp)
                            .height(44.dp)
                    )
                }
            }
        }
    }
}
