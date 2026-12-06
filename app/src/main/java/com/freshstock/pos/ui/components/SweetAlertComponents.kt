package com.freshstock.pos.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PriorityHigh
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors

enum class SweetAlertType {
    SUCCESS,
    ERROR,
    WARNING,
    INFO,
    QUESTION
}

private data class SweetAlertPalette(
    val accent: Color,
    val softBg: Color,
    val icon: ImageVector
)

private fun paletteFor(type: SweetAlertType): SweetAlertPalette = when (type) {
    SweetAlertType.SUCCESS -> SweetAlertPalette(FreshStockColors.GreenPrimary, FreshStockColors.GreenSoft, Icons.Rounded.Check)
    SweetAlertType.ERROR -> SweetAlertPalette(FreshStockColors.BrandBurgundy, FreshStockColors.ErrorSoft, Icons.Rounded.Close)
    SweetAlertType.WARNING -> SweetAlertPalette(FreshStockColors.WarningAmber, FreshStockColors.WarningSoft, Icons.Rounded.PriorityHigh)
    SweetAlertType.INFO -> SweetAlertPalette(FreshStockColors.NavyDark, Color(0xFFE0EAFF), Icons.Rounded.Info)
    SweetAlertType.QUESTION -> SweetAlertPalette(FreshStockColors.GreenTeal, Color(0xFFCCFBF1), Icons.Rounded.HelpOutline)
}

fun classifySweetToastType(message: String): SweetAlertType {
    val lower = message.lowercase()
    return when {
        listOf("fail", "error", "invalid", "denied", "expired", "insufficient", "cannot", "duplicate", "blocked", "unreachable", "read-only").any { it in lower } ->
            SweetAlertType.ERROR
        listOf("warning", "offline", "queued", "grace", "pending").any { it in lower } ->
            SweetAlertType.WARNING
        listOf("saved", "recorded", "created", "updated", "restored", "deleted", "signed in", "activated", "redeemed", "paired", "synced", "posted", "settled", "cleared", "loaded", "recalled", "confirmed", "issued", "dispatched", "printed").any { it in lower } ->
            SweetAlertType.SUCCESS
        else -> SweetAlertType.INFO
    }
}

@Composable
fun SweetAlertBadge(
    type: SweetAlertType,
    sizeDp: Int = 64
) {
    val palette = paletteFor(type)
    val scale = remember { Animatable(0.55f) }
    val pulseTransition = rememberInfiniteTransition(label = "sweetPulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringScale"
    )

    LaunchedEffect(type) {
        scale.snapTo(0.55f)
        scale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size((sizeDp + 16).dp)
    ) {
        Box(
            modifier = Modifier
                .size((sizeDp + 10).dp)
                .scale(ringScale)
                .clip(CircleShape)
                .background(palette.softBg.copy(alpha = 0.65f))
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .scale(scale.value)
                .clip(CircleShape)
                .background(palette.softBg)
                .border(2.5.dp, palette.accent, CircleShape)
        ) {
            Icon(
                imageVector = palette.icon,
                contentDescription = type.name,
                tint = palette.accent,
                modifier = Modifier.size((sizeDp * 0.52f).dp)
            )
        }
    }
}

@Composable
fun FreshSweetConfirmDialog(
    visible: Boolean,
    type: SweetAlertType,
    title: String,
    message: String,
    confirmText: String = "Confirm",
    cancelText: String = "Cancel",
    confirmColor: Color? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    if (!visible) return
    val palette = paletteFor(type)
    val btnColor = confirmColor ?: palette.accent
    val dialogScale = remember { Animatable(0.90f) }
    val dialogAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        dialogScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) {
        dialogAlpha.animateTo(1f, tween(160))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = ContinuousRoundedCornerShape(24.dp),
            color = Color.White,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier
                .widthIn(min = 340.dp, max = 460.dp)
                .padding(20.dp)
                .scale(dialogScale.value)
                .alpha(dialogAlpha.value)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SweetAlertBadge(type = type, sizeDp = 60)

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = FreshStockColors.NavyDark,
                    textAlign = TextAlign.Center
                )

                if (message.isNotBlank()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FreshStockColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                if (extraContent != null) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = extraContent
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (cancelText.isNotBlank()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = ContinuousRoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Text(cancelText, color = FreshStockColors.TextSecondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = btnColor),
                        shape = ContinuousRoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text(confirmText, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun FreshSweetToastBanner(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = !message.isNullOrBlank()
    val safeMsg = message.orEmpty()
    val type = remember(safeMsg) { classifySweetToastType(safeMsg) }
    val palette = paletteFor(type)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { -it / 2 }),
        exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { -it / 2 }),
        modifier = modifier
    ) {
        Surface(
            color = Color.White,
            shape = ContinuousRoundedCornerShape(16.dp),
            shadowElevation = 12.dp,
            border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.35f)),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 540.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.softBg)
                        .border(1.5.dp, palette.accent, CircleShape)
                ) {
                    Icon(
                        imageVector = palette.icon,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (type) {
                            SweetAlertType.SUCCESS -> "Done"
                            SweetAlertType.ERROR -> "Attention"
                            SweetAlertType.WARNING -> "Notice"
                            SweetAlertType.INFO -> "Update"
                            SweetAlertType.QUESTION -> "Confirm"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent
                    )
                    Text(
                        text = safeMsg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = FreshStockColors.NavyDark
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss notification",
                        tint = FreshStockColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
