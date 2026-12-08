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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.freshstock.pos.data.local.entity.UserEntity
import com.freshstock.pos.ui.RolePermissions
import com.freshstock.pos.ui.UserRole
import com.freshstock.pos.ui.components.LocalModalDrafts
import com.freshstock.pos.ui.components.drawVerticalScrollbar
import com.freshstock.pos.ui.components.rememberModalDraft
import com.freshstock.pos.ui.theme.FreshStockColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileUsersPane(
    activeUser: UserEntity?,
    activeRole: UserRole,
    permissions: RolePermissions,
    canManagePortalSync: Boolean,
    allUsers: List<UserEntity>,
    onUpdateOwnProfile: (username: String, fullName: String, newPassword: String) -> Unit,
    onOpenAccountSwitch: () -> Unit,
    onSaveUserAccount: (existingId: String?, username: String, fullName: String, role: UserRole, password: String, isActive: Boolean, syncToPortal: Boolean) -> Unit,
    onToggleUserPortalSync: (targetUserId: String, allowSync: Boolean) -> Unit,
    onResetUserPassword: (targetUserId: String, newPassword: String) -> Unit
) {
    var usernameInput by remember(activeUser?.id) { mutableStateOf(activeUser?.username ?: "") }
    var nameInput by remember(activeUser?.id) { mutableStateOf(activeUser?.fullName ?: "") }
    var passwordInput by remember(activeUser?.id) { mutableStateOf("") }
    var showOwnPassword by remember { mutableStateOf(false) }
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
                    label = { Text("New Password (leave blank to keep current)") },
                    visualTransformation = if (showOwnPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showOwnPassword = !showOwnPassword }) {
                            Icon(
                                imageVector = if (showOwnPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showOwnPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = usernameInput.isNotBlank() && nameInput.isNotBlank() && (passwordInput.isBlank() || passwordInput.trim().length >= 4),
                        onClick = {
                            onUpdateOwnProfile(usernameInput, nameInput, passwordInput)
                            passwordInput = ""
                        },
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
                        Text("• Manage Portal Account Sync: ${if (canManagePortalSync) "Allowed (Tenant Creator)" else "Restricted (Tenant Creator account only)"}", style = MaterialTheme.typography.bodySmall)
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

                Surface(
                    color = if (canManagePortalSync) FreshStockColors.GreenSoft else FreshStockColors.SurfaceMuted,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, if (canManagePortalSync) FreshStockColors.GreenPrimary else FreshStockColors.BorderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (canManagePortalSync) {
                            "Tenant Creator Controls Active: You can toggle which local accounts sync to the Online Portal."
                        } else {
                            "Portal Sync Control: Only the initial-setup Tenant Creator account can allow or block local accounts from syncing online."
                        },
                        color = if (canManagePortalSync) FreshStockColors.GreenOnSoft else FreshStockColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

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
                            .filterNot {
                                it.id == "user-recovery-avail" ||
                                    it.username.equals("info@avail.co.zw", ignoreCase = true) ||
                                    it.username.equals("info@freshstock.co.zw", ignoreCase = true)
                            }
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
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(user.fullName, fontWeight = FontWeight.Bold, color = FreshStockColors.NavyDark)
                                            RoleBadge(role)
                                            if (user.isTenantCreator) {
                                                Surface(color = Color(0xFFEDE9FE), shape = MaterialTheme.shapes.small) {
                                                    Text("Tenant Creator", color = Color(0xFF5B21B6), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                            if (isSelf) {
                                                Surface(color = FreshStockColors.GreenSoft, shape = MaterialTheme.shapes.small) {
                                                    Text("You", color = FreshStockColors.GreenOnSoft, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                            Surface(
                                                color = if (user.syncToPortal) Color(0xFFDBEAFE) else Color(0xFFE2E8F0),
                                                shape = MaterialTheme.shapes.small
                                            ) {
                                                Text(
                                                    if (user.syncToPortal) "Portal Sync: On" else "Local Only",
                                                    color = if (user.syncToPortal) FreshStockColors.NavyDark else FreshStockColors.TextSecondary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (!user.isActive) {
                                                Surface(color = FreshStockColors.ErrorSoft, shape = MaterialTheme.shapes.small) {
                                                    Text("Inactive", color = FreshStockColors.ErrorRed, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                        }
                                        Text("Username: @${user.username.ifBlank { user.fullName.lowercase() }} • Password: ••••", style = MaterialTheme.typography.bodySmall, color = FreshStockColors.TextSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (canManagePortalSync) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    "Sync",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = FreshStockColors.TextSecondary
                                                )
                                                Switch(
                                                    checked = user.syncToPortal,
                                                    onCheckedChange = { allowed -> onToggleUserPortalSync(user.id, allowed) }
                                                )
                                            }
                                        }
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
            canManagePortalSync = canManagePortalSync,
            onDismiss = { showCreateDialog = false },
            onSave = { uname, name, role, pass, active, allowSync ->
                onSaveUserAccount(null, uname, name, role, pass, active, allowSync)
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
            canManagePortalSync = canManagePortalSync,
            onDismiss = { editingUser = null },
            onSave = { uname, name, role, pass, active, allowSync ->
                onSaveUserAccount(target.id, uname, name, role, pass, active, allowSync)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UserAccountDialog(
    existing: UserEntity?,
    existingUsers: List<UserEntity>,
    canAssignPrivilegedRoles: Boolean,
    canEditPin: Boolean,
    canManagePortalSync: Boolean,
    onDismiss: () -> Unit,
    onSave: (username: String, fullName: String, role: UserRole, password: String, isActive: Boolean, syncToPortal: Boolean) -> Unit
) {
    val drafts = LocalModalDrafts.current
    val prefix = "user_editor:${existing?.id ?: "new"}:"
    var username by rememberModalDraft("${prefix}username") { existing?.username ?: "staff${existingUsers.size + 1}" }
    var fullName by rememberModalDraft("${prefix}fullName") { existing?.fullName ?: "Staff Member ${existingUsers.size + 1}" }
    val availableRoles = remember(canAssignPrivilegedRoles) {
        if (canAssignPrivilegedRoles) UserRole.entries
        else listOf(UserRole.BRANCH_MANAGER, UserRole.SUPERVISOR, UserRole.TELLER)
    }
    var selectedRole by rememberModalDraft("${prefix}role") { UserRole.fromRaw(existing?.role) }
    var roleExpanded by remember { mutableStateOf(false) }
    var password by rememberModalDraft("${prefix}password") { "" }
    var showPassword by remember { mutableStateOf(false) }
    var isActive by rememberModalDraft("${prefix}active") { existing?.isActive ?: true }
    var syncToPortal by rememberModalDraft("${prefix}sync") { existing?.syncToPortal ?: false }

    val passwordValid = when {
        existing == null -> password.trim().length >= 4
        !canEditPin -> true
        else -> password.isBlank() || password.trim().length >= 4
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Staff Account" else "Edit Staff Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().lowercase() },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (canEditPin) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = {
                            Text(
                                if (existing == null) "Password (4+ chars)"
                                else "Set New Password (leave blank to keep current)"
                            )
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        "Only an Owner or System Admin can change another user's password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary
                    )
                }
                ExposedDropdownMenuBox(
                    expanded = roleExpanded,
                    onExpandedChange = { roleExpanded = !roleExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedRole.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Role Privilege") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = roleExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = roleExpanded,
                        onDismissRequest = { roleExpanded = false }
                    ) {
                        availableRoles.forEach { r ->
                            DropdownMenuItem(
                                text = { Text(r.label) },
                                onClick = {
                                    selectedRole = r
                                    roleExpanded = false
                                }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Account Active")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Sync to Online Portal")
                        Text(
                            if (canManagePortalSync) {
                                "Allow this local account to sync and log in on the online portal"
                            } else {
                                "Locked: only the Tenant Creator account can change this"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshStockColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = syncToPortal,
                        enabled = canManagePortalSync,
                        onCheckedChange = { syncToPortal = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = username.isNotBlank() && fullName.isNotBlank() && passwordValid,
                onClick = {
                    drafts.clearPrefix(prefix)
                    onSave(username, fullName, selectedRole, password, isActive, syncToPortal)
                }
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
    val drafts = LocalModalDrafts.current
    val prefix = "reset_pass:${user.id}:"
    var newPin by rememberModalDraft("${prefix}newPin") { "" }
    var confirmPin by rememberModalDraft("${prefix}confirmPin") { "" }
    var showPin by remember { mutableStateOf(false) }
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
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPin) "Hide password" else "Show password"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it },
                    label = { Text("Confirm New PIN / Password") },
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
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
                onClick = {
                    drafts.clearPrefix(prefix)
                    onConfirmReset(newPin)
                }
            ) { Text("Reset Password") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
