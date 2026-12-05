package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.freshstock.pos.R
import com.freshstock.pos.data.local.entity.DeviceConfigEntity
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.ui.theme.FreshStockColors

@Composable
fun LoginScreen(
    deviceConfig: DeviceConfigEntity?,
    onLogin: (username: String, password: String) -> UserEntity?
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    fun attemptSignIn() {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            errorMsg = "Enter both username and password."
            return
        }
        val matched = onLogin(cleanUser, cleanPass)
        if (matched == null) {
            errorMsg = "Invalid username or password."
            password = ""
        } else {
            errorMsg = null
        }
    }

    Surface(
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxSize()
            .background(FreshStockColors.ScreenBackdropBrush)
            .imePadding()
            .padding(28.dp)
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Card(
                shape = ContinuousRoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
                border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .widthIn(max = 860.dp)
                    .fillMaxWidth()
                    .height(470.dp)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left: Brand & Privacy Info (Never exposes other users)
                    Column(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                            .background(FreshStockColors.NavyDark)
                            .padding(26.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = ContinuousRoundedCornerShape(14.dp),
                                    color = FreshStockColors.BrandCream,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.freshstock_logo),
                                        contentDescription = "FreshStock Logo",
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Column {
                                    Text(
                                        text = deviceConfig?.companyName ?: "FreshStock POS",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${deviceConfig?.branchCode ?: "BR01"} — ${deviceConfig?.branchName ?: "Main Branch"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FreshStockColors.NavyMuted
                                    )
                                }
                            }

                            HorizontalDivider(color = FreshStockColors.NavyMid)

                            Surface(
                                color = FreshStockColors.NavyMid,
                                shape = ContinuousRoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = FreshStockColors.GreenSoft,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Private Terminal Sign-In",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "Staff accounts are hidden on sign-in for security. Enter your assigned username and password.",
                                            color = FreshStockColors.NavyMuted,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Portal: freshstock.co.zw",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshStockColors.GreenSoft
                            )
                            Text(
                                text = "Avail Technologies • avail.co.zw",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshStockColors.NavyMuted
                            )
                        }
                    }

                    // Right: Username + Password Form
                    Column(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = FreshStockColors.NavyDark)
                                Text(
                                    text = "Operator Sign-In",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.NavyDark
                                )
                            }
                            Text(
                                text = "Cashiers open the POS Counter directly. Supervisors, Managers, Owners & System Admins open the Dashboard.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshStockColors.TextSecondary
                            )

                            Spacer(Modifier.height(4.dp))

                            OutlinedTextField(
                                value = username,
                                onValueChange = {
                                    username = it
                                    errorMsg = null
                                },
                                label = { Text("Username") },
                                placeholder = { Text("Enter your username") },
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
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    errorMsg = null
                                },
                                label = { Text("Password") },
                                placeholder = { Text("Enter your password") },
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
                                modifier = Modifier.fillMaxWidth()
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

                            Spacer(Modifier.height(4.dp))

                            Button(
                                onClick = ::attemptSignIn,
                                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                                shape = ContinuousRoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Text("Sign In", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
