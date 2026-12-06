package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.freshstock.pos.R
import com.freshstock.pos.sync.PosRegistrationRequest
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors

@Composable
fun InitialSetupScreen(
    isBusy: Boolean,
    statusMessage: String?,
    onCompleteSetup: (portalUrl: String, request: PosRegistrationRequest) -> Unit,
    onLoadDemoShop: () -> Unit
) {
    var companyName by remember { mutableStateOf("") }
    var ownerFirstNames by remember { mutableStateOf("") }
    var ownerLastName by remember { mutableStateOf("") }
    var ownerEmail by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var branchName by remember { mutableStateOf("Main Branch") }
    var branchCode by remember { mutableStateOf("BR01") }
    var physicalAddress by remember { mutableStateOf("") }
    var currencyCode by remember { mutableStateOf("USD") }
    var portalUrl by remember { mutableStateOf("https://freshstock.co.zw") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FreshStockColors.ScreenBackdropBrush)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = ContinuousRoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = FreshStockColors.GlassSurface),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight),
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Welcome to FreshStock POS",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = FreshStockColors.NavyDark
                        )
                        Text(
                            "Set up your company and owner account. Your email and password will also create your Portal workspace automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it; validationError = null },
                    label = { Text("Company Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = ownerFirstNames,
                        onValueChange = { ownerFirstNames = it; validationError = null },
                        label = { Text("Owner First Name(s) *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ownerLastName,
                        onValueChange = { ownerLastName = it; validationError = null },
                        label = { Text("Owner Last Name *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = ownerEmail,
                        onValueChange = { ownerEmail = it; validationError = null },
                        label = { Text("Email *") },
                        placeholder = { Text("owner@company.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; validationError = null },
                        label = { Text("Business Phone(s) separated by / *") },
                        placeholder = { Text("+263 77 123 4567 / +263 71 987 6543") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; validationError = null },
                        label = { Text("Password (min 4 chars) *") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; validationError = null },
                        label = { Text("Confirm Password *") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = branchName,
                        onValueChange = { branchName = it; validationError = null },
                        label = { Text("Branch Name *") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = branchCode,
                        onValueChange = { branchCode = it.uppercase(); validationError = null },
                        label = { Text("Branch Code *") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                }

                OutlinedTextField(
                    value = physicalAddress,
                    onValueChange = { physicalAddress = it },
                    label = { Text("Physical Address") },
                    placeholder = { Text("Street, Suburb, City") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Base Currency:",
                        style = MaterialTheme.typography.labelLarge,
                        color = FreshStockColors.NavyDark,
                        fontWeight = FontWeight.SemiBold
                    )
                    listOf("USD", "ZWG", "ZAR").forEach { code ->
                        FilterChip(
                            selected = currencyCode == code,
                            onClick = { currencyCode = code },
                            label = { Text(code) }
                        )
                    }
                }

                OutlinedTextField(
                    value = portalUrl,
                    onValueChange = { portalUrl = it },
                    label = { Text("Portal URL") },
                    supportingText = {
                        Text(
                            "Syncing automatically prefixes this URL with your company domain returned when your Portal workspace is created.",
                            style = MaterialTheme.typography.labelSmall,
                            color = FreshStockColors.TextSecondary
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val err = validationError ?: statusMessage
                if (!err.isNullOrBlank()) {
                    Surface(
                        color = FreshStockColors.ErrorSoft,
                        shape = ContinuousRoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            color = FreshStockColors.ErrorRed,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = onLoadDemoShop
                    ) {
                        Text("Load Demo Butchery")
                    }

                    Button(
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                        onClick = {
                            val cleanCompany = companyName.trim()
                            val cleanFirst = ownerFirstNames.trim()
                            val cleanLast = ownerLastName.trim()
                            val fullOwner = "$cleanFirst $cleanLast".trim()
                            val cleanEmail = ownerEmail.trim().lowercase()
                            val cleanPass = password.trim()
                            val cleanConfirm = confirmPassword.trim()
                            val cleanPhone = phone.trim()
                            val cleanBranch = branchName.trim()
                            val cleanCode = branchCode.trim().uppercase()
                            when {
                                cleanCompany.isEmpty() -> validationError = "Company Name is required."
                                cleanFirst.isEmpty() -> validationError = "Owner First Name(s) is required."
                                cleanLast.isEmpty() -> validationError = "Owner Last Name is required."
                                cleanEmail.isEmpty() || !cleanEmail.contains("@") -> validationError = "A valid Email is required."
                                cleanPhone.isEmpty() -> validationError = "Business Phone is required."
                                cleanPass.length < 4 -> validationError = "Password must be at least 4 characters."
                                cleanPass != cleanConfirm -> validationError = "Password confirmation does not match."
                                cleanBranch.isEmpty() || cleanCode.isEmpty() -> validationError = "Branch Name and Branch Code are required."
                                else -> onCompleteSetup(
                                    portalUrl.trim().ifBlank { "https://freshstock.co.zw" },
                                    PosRegistrationRequest(
                                        companyName = cleanCompany,
                                        ownerName = fullOwner,
                                        ownerFirstName = cleanFirst,
                                        ownerLastName = cleanLast,
                                        email = cleanEmail,
                                        username = cleanEmail,
                                        password = cleanPass,
                                        branchName = cleanBranch,
                                        branchCode = cleanCode,
                                        currencyCode = currencyCode,
                                        phone = cleanPhone,
                                        branchAddress = physicalAddress.trim()
                                    )
                                )
                            }
                        }
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp).padding(end = 6.dp)
                            )
                        }
                        Text(if (isBusy) "Creating Workspace..." else "Create Shop & Start 30-Day Trial")
                    }
                }
            }
        }
    }
}
