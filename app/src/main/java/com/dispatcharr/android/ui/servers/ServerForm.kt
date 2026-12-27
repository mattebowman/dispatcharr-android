package com.dispatcharr.android.ui.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dispatcharr.android.data.model.AuthMode
import com.dispatcharr.android.data.model.ServerProfile

/**
 * Add-a-server form + saved-server list. Used both as the first-run screen
 * and from Settings.
 */
@Composable
fun ServerForm(
    onConnect: (name: String, baseUrl: String, authMode: AuthMode, apiKey: String?, username: String?, password: String?) -> Unit,
    connecting: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var authMode by remember { mutableStateOf(AuthMode.API_KEY) }
    var apiKey by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    // No verticalScroll here: ServerForm is always embedded inside a scrolling
    // parent (SettingsRoute). Nesting two vertical scrollers crashes with
    // infinite-height constraints.
    Column(modifier = modifier.padding(16.dp)) {
        Text("Connect to Dispatcharr", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Enter the address of your Dispatcharr server. Generate an API key in " +
                "Dispatcharr under User Settings → API Keys (recommended), or sign in " +
                "with your Dispatcharr username and password.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )

        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text("Server address") },
            placeholder = { Text("https://dispatcharr.example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Profile name (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        Row(modifier = Modifier.padding(top = 12.dp)) {
            FilterChip(
                selected = authMode == AuthMode.API_KEY,
                onClick = { authMode = AuthMode.API_KEY },
                label = { Text("API key") },
            )
            FilterChip(
                selected = authMode == AuthMode.PASSWORD,
                onClick = { authMode = AuthMode.PASSWORD },
                label = { Text("Username / password") },
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        if (authMode == AuthMode.API_KEY) {
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API key") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        } else {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        if (error != null) {
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        Button(
            onClick = { onConnect(name, baseUrl, authMode, apiKey, username, password) },
            enabled = !connecting && baseUrl.isNotBlank() &&
                (if (authMode == AuthMode.API_KEY) apiKey.isNotBlank()
                else username.isNotBlank() && password.isNotBlank()),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
            if (connecting) {
                CircularProgressIndicator(modifier = Modifier.padding(4.dp))
            } else {
                Text("Connect")
            }
        }
    }
}

@Composable
fun ServerListCard(
    profile: ServerProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .selectable(selected = isActive, onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    profile.baseUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isActive) {
                Text("Active", color = MaterialTheme.colorScheme.primary)
            }
            Button(onClick = onRemove) { Text("Remove") }
        }
    }
}
