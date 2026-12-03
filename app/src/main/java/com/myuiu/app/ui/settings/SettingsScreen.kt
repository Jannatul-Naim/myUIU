package com.myuiu.app.ui.settings

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.myuiu.app.app
import com.myuiu.app.data.Credentials
import com.myuiu.app.data.Portal

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val credentials = context.app.credentials
    val settings = context.app.settings

    var offerToSave by remember { mutableStateOf(settings.offerToSavePasswords) }
    var autoSignIn by remember { mutableStateOf(settings.autoSignIn) }
    // Bumped after every change so the saved-login list re-reads the store.
    var version by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Portal?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }

        item { SectionTitle("Passwords") }
        item {
            ElevatedCard {
                SwitchRow(
                    title = "Offer to save passwords",
                    subtitle = "Ask after you sign in to UCAM, UCAM Cloud or ELMS",
                    checked = offerToSave,
                    onChange = { offerToSave = it; settings.offerToSavePasswords = it },
                )
                SwitchRow(
                    title = "Sign in automatically",
                    subtitle = "Press the login button for you after filling a saved password",
                    checked = autoSignIn,
                    onChange = { autoSignIn = it; settings.autoSignIn = it },
                )
            }
        }

        item { SectionTitle("Saved logins") }
        items(Portal.withLogin) { portal ->
            val saved = remember(version) { credentials.load(portal) }
            ElevatedCard(Modifier.fillMaxWidth()) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(portal.title) },
                    supportingContent = {
                        Text(saved?.let { "Saved: ${it.username.ifEmpty { "(no username)" }}" } ?: "Not saved")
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
                "Passwords are encrypted with a key kept in your phone's secure keystore. " +
                    "They are never uploaded or backed up, and are only filled in on the " +
                    "portal they belong to.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item { SectionTitle("Privacy") }
        item {
            OutlinedButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Sign out of all portals")
            }
        }

        item {
            Text(
                "myUIU is an unofficial app made by students. It is not affiliated with " +
                    "United International University. Always confirm results on UCAM.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    editing?.let { portal ->
        EditLoginDialog(
            portal = portal,
            initial = credentials.load(portal),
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
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                    confirmSignOut = false
                    Toast.makeText(context, "Signed out", Toast.LENGTH_SHORT).show()
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun EditLoginDialog(
    portal: Portal,
    initial: Credentials?,
    onDismiss: () -> Unit,
    onSave: (Credentials) -> Unit,
) {
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }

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
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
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
            TextButton(
                enabled = password.isNotEmpty(),
                onClick = { onSave(Credentials(username.trim(), password)) },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
