package com.freshstock.pos.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.freshstock.pos.R
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LoginScreen(
    deviceConfig: DeviceConfigEntity?,
    onLogin: suspend (username: String, password: String) -> UserEntity?
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val formBringIntoView = remember { BringIntoViewRequester() }

    fun ensureFormVisible() {
        scope.launch {
            formBringIntoView.bringIntoView()
            delay(220L)
            formBringIntoView.bringIntoView()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "loginCircleAnim")
    val circleRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "circleRotation"
    )

    fun attemptSignIn() {
        if (isSigningIn) return
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            errorMsg = "Enter both username and password or OTP."
            return
        }
        scope.launch {
            isSigningIn = true
            val matched = onLogin(cleanUser, cleanPass)
            isSigningIn = false
            if (matched == null) {
                errorMsg = "Invalid username, password, or expired OTP."
                password = ""
            } else {
                errorMsg = null
            }
        }
    }

    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .background(FreshStockColors.ScreenBackdropBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompactHeight = maxHeight < 460.dp
            val outerPad = if (isCompactHeight) 12.dp else 28.dp
            val minViewportHeight = (maxHeight - outerPad * 2).coerceAtLeast(0.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(outerPad),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minViewportHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = ContinuousRoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                        border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                        modifier = Modifier
                            .widthIn(max = 880.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left: Centered Logo in White Rotating Circle, Company & Branch, Copyright & Avail Logo
                            Column(
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxHeight()
                                    .background(FreshStockColors.NavyDark)
                                    .padding(if (isCompactHeight) 16.dp else 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (!isCompactHeight) {
                                    Spacer(Modifier.height(6.dp))
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
                                ) {
                                    // Centered logo in a white rotating circle
                                    Box(
                                        modifier = Modifier.size(if (isCompactHeight) 96.dp else 148.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { rotationZ = circleRotation }
                                        ) {
                                            val strokeWidth = (if (isCompactHeight) 4.dp else 5.dp).toPx()
                                            drawCircle(
                                                color = Color.White.copy(alpha = 0.25f),
                                                style = Stroke(width = strokeWidth)
                                            )
                                            drawArc(
                                                color = Color.White,
                                                startAngle = 0f,
                                                sweepAngle = 95f,
                                                useCenter = false,
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                            )
                                            drawArc(
                                                color = Color.White,
                                                startAngle = 180f,
                                                sweepAngle = 95f,
                                                useCenter = false,
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White,
                                            shadowElevation = 6.dp,
                                            modifier = Modifier.size(if (isCompactHeight) 82.dp else 128.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.freshstock_logo),
                                                contentDescription = "FreshStock Logo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(if (isCompactHeight) 4.dp else 6.dp)
                                                    .clip(CircleShape)
                                            )
                                        }
                                    }

                                    Text(
                                        text = deviceConfig?.companyName?.ifBlank { "FreshStock POS" } ?: "FreshStock POS",
                                        style = if (isCompactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "${deviceConfig?.branchCode ?: "BR01"} - ${deviceConfig?.branchName ?: "Main Branch"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = FreshStockColors.NavyMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                // Copyright & Avail Logo
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Copyright 2026 Avail Technologies",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FreshStockColors.NavyMuted,
                                        textAlign = TextAlign.Center
                                    )
                                    if (!isCompactHeight) {
                                        Surface(
                                            color = Color.White,
                                            shape = ContinuousRoundedCornerShape(10.dp),
                                            shadowElevation = 2.dp
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.avail_logo),
                                                contentDescription = "Avail Technologies",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                                                    .width(118.dp)
                                                    .height(32.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Right: Username + Password + Login button
                            Column(
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight()
                                    .padding(if (isCompactHeight) 20.dp else 32.dp)
                                    .bringIntoViewRequester(formBringIntoView),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 10.dp else 14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = FreshStockColors.NavyDark)
                                        Text(
                                            text = "Operator Login",
                                            style = if (isCompactHeight) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = FreshStockColors.NavyDark
                                        )
                                    }
                                    if (!isCompactHeight) {
                                        Text(
                                            text = "Sign in with your POS password, temporary OTP, or recovery email.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FreshStockColors.TextSecondary
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }

                                    OutlinedTextField(
                                        value = username,
                                        onValueChange = {
                                            username = it
                                            errorMsg = null
                                        },
                                        label = { Text("Username") },
                                        placeholder = { Text("Enter username or email") },
                                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                        ),
                                        shape = ContinuousRoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { if (it.isFocused) ensureFormVisible() }
                                    )

                                    OutlinedTextField(
                                        value = password,
                                        onValueChange = {
                                            password = it
                                            errorMsg = null
                                        },
                                        label = { Text("Password") },
                                        placeholder = { Text("Enter password") },
                                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                        trailingIcon = {
                                            IconButton(onClick = { showPassword = !showPassword }) {
                                                Icon(
                                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                                )
                                            }
                                        },
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { attemptSignIn() }
                                        ),
                                        shape = ContinuousRoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { if (it.isFocused) ensureFormVisible() }
                                    )

                                    if (!errorMsg.isNullOrBlank()) {
                                        Surface(
                                            color = FreshStockColors.ErrorSoft,
                                            shape = ContinuousRoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = errorMsg!!,
                                                color = FreshStockColors.ErrorRed,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }

                                    if (!isCompactHeight) {
                                        Spacer(Modifier.height(4.dp))
                                    }

                                    Button(
                                        onClick = ::attemptSignIn,
                                        enabled = !isSigningIn,
                                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                        shape = ContinuousRoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (isCompactHeight) 46.dp else 52.dp)
                                    ) {
                                        Text(
                                            if (isSigningIn) "Verifying..." else "Login",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
