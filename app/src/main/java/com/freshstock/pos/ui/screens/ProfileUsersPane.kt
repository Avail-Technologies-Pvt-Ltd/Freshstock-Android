package com.freshstock.pos.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.UserRole
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.theme.FreshStockColors

@Composable
fun ProfileUsersPane(
    activeUser: UserEntity?,
    activeRole: UserRole,
    permissions: RolePermissions,
    allUsers: List<UserEntity>,
    onUpdateOwnProfile: (username: String, fullName: String, newPassword: String) -> Unit,
    onOpenAccountSwitch: () -> Unit,
    onSaveUserAccount: (existingId: String?, username: String, fullName: String, role: UserRole, password: String, isActive: Boolean) -> Unit,
    onResetUserPassword: (targetUserId: String, newPassword: String) -> Unit
) {
    var usernameInput by remember(activeUser) { mutableStateOf(activeUser?.username ?: "") }
    var nameInput by remember(activeUser) { mutableStateOf(activeUser?.fullName ?: "") }
    var passwordInput by remember(activeUser) { mutableStateOf(activeUser?.pinHash ?: "") }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var resetTargetUser by remember { mutableStateOf<UserEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .drawVerticalScrollbar(scrollState)
            .verticalScroll(scrollState)
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left: Active User Profile & PIN
        Card(
            modifier = Modifier.weight(0.45f),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("My Profile & Password", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                    RoleBadge(activeRole)
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { usernameInput = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text("Password (4+ chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onUpdateOwnProfile(usernameInput, nameInput, passwordInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary)
                    ) {
                        Text("Save My Profile", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(onClick = onOpenAccountSwitch) {
                        Text("Switch Account", maxLines = 1, softWrap = false)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Surface(
                    color = FreshStockColors.SurfaceMuted,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, FreshStockColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Role Access Summary", fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text("• Dashboard & Analytics: ${if (permissions.canAccessDashboard) "Allowed" else "POS Direct"}", style = MaterialTheme.typography.bodySmall)
                        Text("• POS Counter (Currencies & Mass Units): Allowed", style = MaterialTheme.typography.bodySmall)
                        Text("• Products, Stock, Batches & Invoices: ${if (permissions.canAccessSupplierIntake) "Allowed" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Financial Margins & Stock Value: ${if (permissions.canSeeProfitAndCost) "Allowed" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Void Transactions: ${if (permissions.canVoidSales) "Allowed" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Settings (Preferences, Config & Backups): ${if (permissions.canAccessSettings) "Allowed" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Manage Staff Accounts: ${if (permissions.canManageUsers) "Allowed" else "Restricted"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Reset Other Users' Passwords / PINs: ${if (permissions.canResetUserPasswords) "Allowed" else "Restricted (Owner / System Admin only)"}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Right: Staff Account Management (Owner, System Admin & Branch Manager)
        Card(
            modifier = Modifier.weight(0.55f),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, FreshStockColors.BorderLight)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("User Accounts & Roles", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                        Text(
                            if (permissions.canResetUserPasswords) {
                                "Manage roles and reset passwords / PINs for staff accounts"
                            } else {
                                "System Admin, Owner, Branch Manager, Supervisor & Teller roles"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    if (permissions.canManageUsers) {
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.NavyDark)
                        ) {
                            Text("+ Add User", maxLines = 1, softWrap = false)
                        }
                    }
                }

                HorizontalDivider(color = FreshStockColors.BorderLight)

                if (!permissions.canManageUsers) {
                    Surface(
                        color = FreshStockColors.WarningSoft,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Only a System Admin, Owner, or Branch Manager can create, edit, or deactivate staff accounts.",
                            color = FreshStockColors.WarningAmber,
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        allUsers
                            .filterNot { it.id == "user-recovery-avail" || it.username.equals("info@freshstock.co.zw", ignoreCase = true) }
                            .forEach { user ->
                            val role = UserRole.fromRaw(user.role)
                            val isSelf = user.id == activeUser?.id
                            val canEditTarget = permissions.canResetUserPasswords ||
                                isSelf ||
                                (role != UserRole.OWNER && role != UserRole.SYSTEM_ADMIN)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = FreshStockColors.SurfaceMuted),
                                border = BorderStroke(1.dp, FreshStockColors.BorderLight)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(user.fullName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                            RoleBadge(role)
                                            if (isSelf) {
                                                Surface(color = FreshStockColors.GreenSoft, shape = MaterialTheme.shapes.small) {
                                                    Text("You", color = FreshStockColors.GreenOnSoft, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                            if (!user.isActive) {
                                                Surface(color = FreshStockColors.ErrorSoft, shape = MaterialTheme.shapes.small) {
                                                    Text("Inactive", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                        }
                                        Text("Username: @${user.username.ifBlank { user.fullName.lowercase() }} • Password: ••••", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (permissions.canResetUserPasswords && !isSelf) {
                                            OutlinedButton(onClick = { resetTargetUser = user }) {
                                                Text("Reset Password", color = FreshStockColors.WarningAmber, maxLines = 1, softWrap = false)
                                            }
                                        }
                                        if (canEditTarget) {
                                            OutlinedButton(onClick = { editingUser = user }) {
                                                Text("Edit", maxLines = 1, softWrap = false)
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
    }

    if (showCreateDialog) {
        UserAccountDialog(
            existing = null,
            existingUsers = allUsers,
            canAssignPrivilegedRoles = permissions.canResetUserPasswords,
            canEditPin = true,
            onDismiss = { showCreateDialog = false },
            onSave = { uname, name, role, pass, active ->
                onSaveUserAccount(null, uname, name, role, pass, active)
                showCreateDialog = false
            }
        )
    }

    editingUser?.let { target ->
        UserAccountDialog(
            existing = target,
            existingUsers = allUsers,
            canAssignPrivilegedRoles = permissions.canResetUserPasswords,
            canEditPin = permissions.canResetUserPasswords || target.id == activeUser?.id,
            onDismiss = { editingUser = null },
            onSave = { uname, name, role, pass, active ->
                onSaveUserAccount(target.id, uname, name, role, pass, active)
                editingUser = null
            }
        )
    }

    resetTargetUser?.let { target ->
        ResetPasswordPinDialog(
            user = target,
            onDismiss = { resetTargetUser = null },
            onConfirmReset = { newPass ->
                onResetUserPassword(target.id, newPass)
                resetTargetUser = null
            }
        )
    }
}

@Composable
fun RoleBadge(role: UserRole) {
    val (bg, fg) = when (role) {
        UserRole.SYSTEM_ADMIN -> Color(0xFFEDE9FE) to Color(0xFF5B21B6)
        UserRole.OWNER -> FreshStockColors.WarningSoft to FreshStockColors.WarningAmber
        UserRole.BRANCH_MANAGER -> FreshStockColors.GreenSoft to FreshStockColors.GreenOnSoft
        UserRole.SUPERVISOR -> Color(0xFFE0E7FF) to FreshStockColors.NavyDark
        UserRole.TELLER -> Color(0xFFE2E8F0) to FreshStockColors.TextSecondary
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            text = role.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserAccountDialog(
    existing: UserEntity?,
    existingUsers: List<UserEntity>,
    canAssignPrivilegedRoles: Boolean,
    canEditPin: Boolean,
    onDismiss: () -> Unit,
    onSave: (username: String, fullName: String, role: UserRole, password: String, isActive: Boolean) -> Unit
) {
    var username by remember { mutableStateOf(existing?.username ?: "staff${existingUsers.size + 1}") }
    var fullName by remember { mutableStateOf(existing?.fullName ?: "Staff Member ${existingUsers.size + 1}") }
    val availableRoles = remember(canAssignPrivilegedRoles) {
        if (canAssignPrivilegedRoles) UserRole.entries
        else listOf(UserRole.BRANCH_MANAGER, UserRole.SUPERVISOR, UserRole.TELLER)
    }
    var selectedRole by remember { mutableStateOf(UserRole.fromRaw(existing?.role)) }
    var password by remember { mutableStateOf(existing?.pinHash ?: "") }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Staff Account" else "Edit Staff Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = username, onValueChange = { username = it.trim().lowercase() }, label = { Text("Username") }, singleLine = true)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true)
                if (canEditPin) {
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password (4+ chars)") }, singleLine = true)
                } else {
                    Text(
                        "Only an Owner or System Admin can reset another user's password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }
                Text("Role Privilege", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableRoles.forEach { r ->
                        FilterChip(
                            selected = selectedRole == r,
                            onClick = { selectedRole = r },
                            label = { Text(r.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Account Active")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = username.isNotBlank() && fullName.isNotBlank() && (!canEditPin || password.trim().length >= 4),
                onClick = { onSave(username, fullName, selectedRole, password, isActive) }
            ) { Text("Save Account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ResetPasswordPinDialog(
    user: UserEntity,
    onDismiss: () -> Unit,
    onConfirmReset: (newPin: String) -> Unit
) {
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    val mismatch = confirmPin.isNotEmpty() && newPin.trim() != confirmPin.trim()
    val valid = newPin.trim().length >= 4 && newPin.trim() == confirmPin.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reset Password / PIN", color = FreshStockColors.NavyDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Set a new login PIN / password for ${user.fullName} (${UserRole.fromRaw(user.role).label}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = FreshStockColors.TextSecondary
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("New PIN / Password (4+ chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it },
                    label = { Text("Confirm New PIN / Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (mismatch) {
                    Text("PIN confirmation does not match.", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                colors = ButtonDefaults.buttonColors(containerColor = FreshStockColors.GreenPrimary),
                onClick = { onConfirmReset(newPin) }
            ) { Text("Reset Password") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
