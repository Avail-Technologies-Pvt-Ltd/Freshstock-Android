package com.freshstock.pos.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.R
import com.freshstock.pos.ui.theme.FreshStockColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    isAppReady: Boolean,
    onSplashComplete: () -> Unit
) {
    val logoScale = remember { Animatable(0.82f) }
    val contentAlpha = remember { Animatable(0f) }
    val uriHandler = LocalUriHandler.current

    val infiniteTransition = rememberInfiniteTransition(label = "splashLoader")
    val barOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "barOffset"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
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
        contentAlpha.animateTo(1f, animationSpec = tween(durationMillis = 550))
    }

    LaunchedEffect(isAppReady) {
        delay(2000L)
        if (isAppReady) {
            onSplashComplete()
        } else {
            while (!isAppReady) {
                delay(120L)
            }
            onSplashComplete()
        }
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
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Surface(
                shape = ContinuousRoundedCornerShape(30.dp),
                color = FreshStockColors.BrandCream,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, Color(0xFFE8DFD3)),
                modifier = Modifier
                    .size(230.dp)
                    .scale(logoScale.value)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.freshstock_logo),
                    contentDescription = "FreshStock Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Butchery & Wholesale Offline-First POS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FreshStockColors.NavyDark
                )

                // Animated frosted pill progress track
                Box(
                    modifier = Modifier
                        .width(280.dp)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(FreshStockColors.BorderLight)
                ) {
                    val segmentWidthFraction = 0.42f
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(segmentWidthFraction)
                            .align(Alignment.CenterStart)
                            .padding(start = (barOffset * 162f).dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(FreshStockColors.NavyDark, FreshStockColors.GreenPrimary)
                                )
                            )
                    )
                }

                Text(
                    text = "Loading FIFO inventory, multi-currency & terminal ledger...",
                    style = MaterialTheme.typography.bodySmall,
                    color = FreshStockColors.TextSecondary,
                    modifier = Modifier.alpha(pulseAlpha)
                )
            }
        }

        // Bottom Avail Technologies credit footer
        Surface(
            color = FreshStockColors.GlassSurface,
            shape = ContinuousRoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clickable {
                    runCatching { uriHandler.openUri("https://avail.co.zw") }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(FreshStockColors.GreenPrimary)
                )
                Text(
                    text = "The software is developed by Avail Technologies",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = FreshStockColors.TextSecondary
                )
                Surface(
                    color = FreshStockColors.NavyDark,
                    shape = ContinuousRoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "avail.co.zw",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
