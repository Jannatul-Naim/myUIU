package com.myuiu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myuiu.AppGraph
import com.myuiu.domain.portal.Credentials
import com.myuiu.domain.portal.Portal

@Composable
fun SettingsScreen(graph: AppGraph) {
    val credentials = graph.credentials
    val settings = graph.settings
    val platform = graph.platform

    var offerToSave by remember { mutableStateOf(settings.offerToSavePasswords) }
    var autoSignIn by remember { mutableStateOf(settings.autoSignIn) }
    var autoDownload by remember { mutableStateOf(settings.elmsAutoDownload) }
    var wifiOnly by remember { mutableStateOf(settings.elmsWifiOnly) }
    // Bumped after every change so the saved-login list re-reads the store.
    var version by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Portal?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val column = Modifier.fillMaxWidth().widthIn(max = 720.dp)
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = column)
        }

        item { SectionTitle("Signing in", column) }
        item {
            ElevatedCard(column) {
                SwitchRow(
                    title = "Sign in automatically",
                    subtitle = "Open portals straight on their home page using your saved login",
                    checked = autoSignIn,
                    onChange = { autoSignIn = it; settings.autoSignIn = it },
                )
                SwitchRow(
                    title = "Offer to save passwords",
                    subtitle = "Ask after you sign in to UCAM, UCAM Cloud or ELMS",
                    checked = offerToSave,
                    onChange = { offerToSave = it; settings.offerToSavePasswords = it },
                )
            }
        }

        item { SectionTitle("Saved logins", column) }
        items(Portal.withLogin) { portal ->
            val saved = remember(version) { credentials.load(portal) }
            val inherited = remember(version) { if (saved == null) credentials.loginFor(portal) else null }
            ElevatedCard(column) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(portal.title) },
                    supportingContent = {
                        Text(
                            when {
                                saved != null -> "Saved: ${saved.username.ifEmpty { "(no username)" }}"
                                inherited != null -> "Uses your UCAM login (${inherited.username})"
                                else -> "Not saved"
                            },
                        )
                    },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { editing = portal }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit ${portal.title} login")
                            }
                            if (saved != null) {
                                IconButton(onClick = {
                                    credentials.delete(portal)
                                    version++
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${portal.title} login")
                                }
                            }
                        }
                    },
                )
            }
        }
        item {
            Text(
                "Passwords are encrypted with a key kept in this device's secure storage. " +
                    "They are never uploaded or backed up, and are only filled in on the " +
                    "portal they belong to.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = column,
            )
        }

        item { SectionTitle("ELMS files", column) }
        item {
            ElevatedCard(column) {
                SwitchRow(
                    title = "Download new files automatically",
                    subtitle = "After each scan, save new slides, documents and public Drive files to ${platform.files.rootLabel}",
                    checked = autoDownload,
                    onChange = { autoDownload = it; settings.elmsAutoDownload = it },
                )
                if (!platform.isDesktop) {
                    SwitchRow(
                        title = "Only on Wi-Fi",
                        subtitle = "Don't use mobile data for automatic downloads",
                        checked = wifiOnly,
                        enabled = autoDownload,
                        onChange = { wifiOnly = it; settings.elmsWifiOnly = it },
                    )
                }
            }
        }

        item { SectionTitle("Privacy", column) }
        item {
            OutlinedButton(onClick = { confirmSignOut = true }, modifier = column) {
                Text("Sign out of all portals")
            }
        }

        item {
            Text(
                "myUIU is an unofficial app made by students. It is not affiliated with " +
                    "United International University. Always confirm results on UCAM.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = column.padding(top = 8.dp),
            )
        }
    }

    editing?.let { portal ->
        EditLoginDialog(
            portal = portal,
            initial = credentials.loginFor(portal),
            onDismiss = { editing = null },
            onSave = {
                credentials.save(portal, it)
                editing = null
                version++
            },
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out of all portals?") },
            text = { Text("This clears cookies and site data. Saved passwords are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    platform.clearBrowserData()
                    credentials.elmsToken = null
                    confirmSignOut = false
                    platform.showMessage("Signed out")
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

@Composable
fun EditLoginDialog(
    portal: Portal,
    initial: Credentials?,
    onDismiss: () -> Unit,
    onSave: (Credentials) -> Unit,
) {
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val canSave = password.isNotEmpty()
    fun save() {
        if (canSave) onSave(Credentials(username.trim(), password))
    }
    LaunchedEffect(Unit) { (if (username.isEmpty()) usernameFocus else passwordFocus).requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${portal.title} login") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Student ID / username") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                    modifier = Modifier.focusRequester(usernameFocus),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.focusRequester(passwordFocus),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                            )
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = ::save) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
