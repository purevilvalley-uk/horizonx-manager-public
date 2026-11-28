// SPDX-License-Identifier: GPL-3.0-or-later
// Horizon X manager: PHH Superuser backend fork of KernelSU manager

package com.koushikdutta.superuser

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val Accent = Color(0xFFE8A33D)
private val Granted = Color(0xFF57C785)
private val Denied = Color(0xFFE06C6C)
private val Muted = Color(0xFF8B949C)

@Composable
fun HorizonXApp() {
    val context = LocalContext.current
    val activity = context as? Activity
    val handler = remember { Handler(Looper.getMainLooper()) }

    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var logs by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var pending by remember { mutableStateOf<PendingRequest?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    var showSystem by remember {
        mutableStateOf(PhhBackend.setting(context, "show_system_apps", "true") == "true")
    }
    var showLogs by remember {
        mutableStateOf(PhhBackend.setting(context, "show_logs", "true") == "true")
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun refresh() {
        apps = AppInventory.load(context)
        logs = PhhBackend.logs(context)
    }

    fun decide(allow: Boolean, persist: Boolean) {
        val request = pending ?: return
        request.reply(allow)
        PhhBackend.decide(context, request.info, allow, persist)
        pending = null
        refresh()
        tab = 3
    }

    LaunchedEffect(Unit) {
        refresh()
        val socket = activity?.intent?.getStringExtra("socket")
        if (!socket.isNullOrEmpty()) {
            Thread {
                val request = PhhBackend.awaitRequest(socket)
                handler.post {
                    if (request != null) {
                        pending = request
                        tab = 2
                    }
                }
            }.start()
        }
    }

    val scheme = darkColorScheme(
        primary = Accent,
        background = Color(0xFF101316),
        surface = Color(0xFF171B1F),
        onBackground = Color(0xFFE7EAED),
        onSurface = Color(0xFFE7EAED)
    )

    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF14181C)) {
                    val labels = listOf("Superuser", "Requests", "Logs", "Settings")
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            label = { Text(label) },
                            icon = {}
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                Text(
                    "HORIZON X",
                    color = Accent,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                when (tab) {
                    0 -> AppsTab(
                        apps = apps,
                        query = query,
                        onQuery = { query = it },
                        filter = filter,
                        onFilter = { filter = it },
                        showSystem = showSystem,
                        onOpen = { selected = it }
                    )
                    1 -> RequestsTab(pending, ::decide)
                    2 -> LogsTab(logs, showLogs)
                    3 -> SettingsTab(
                        context = context,
                        showSystem = showSystem,
                        onShowSystem = {
                            showSystem = it
                            PhhBackend.setSetting(context, "show_system_apps", it.toString())
                        },
                        showLogs = showLogs,
                        onShowLogs = {
                            showLogs = it
                            PhhBackend.setSetting(context, "show_logs", it.toString())
                        },
                        onNotify = {
                            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    )
                }
            }
        }
    }

    val app = selected
    if (app != null) {
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(app.label) },
            text = {
                Column {
                    Text(app.packageName, fontFamily = FontFamily.Monospace, color = Muted)
                    Text("UID ${app.uid} · ${if (app.isSystem) "System" else "User"}")
                    Text(
                        if (app.granted) "Root: granted" else "Root: not granted",
                        color = if (app.granted) Granted else Denied
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    PhhBackend.grant(context, app.uid, app.label, app.packageName)
                    selected = null
                    refresh()
                }) { Text("Grant always") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        PhhBackend.revoke(context, app.uid)
                        selected = null
                        refresh()
                    }) { Text("Revoke") }
                    TextButton(onClick = { selected = null }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun AppsTab(
    apps: List<AppEntry>,
    query: String,
    onQuery: (String) -> Unit,
    filter: Int,
    onFilter: (Int) -> Unit,
    showSystem: Boolean,
    onOpen: (AppEntry) -> Unit
) {
    val filters = listOf("All", "User", "System", "Granted")
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            label = { Text("Search apps") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            filters.forEachIndexed { index, label ->
                FilterChip(
                    selected = filter == index,
                    onClick = { onFilter(index) },
                    label = { Text(label) }
                )
            }
        }
        val visible = apps.filter { app ->
            val matchesQuery = query.isBlank() ||
                app.label.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            val matchesFilter = when (filter) {
                1 -> !app.isSystem
                2 -> app.isSystem
                3 -> app.granted
                else -> true
            }
            matchesQuery && matchesFilter && (showSystem || !app.isSystem || filter == 2)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            items(visible, key = { it.packageName }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = app.icon,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp)
                    )
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${app.packageName} · UID ${app.uid}",
                            color = Muted,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { onOpen(app) }) {
                        Text(
                            if (app.granted) "GRANTED" else "DENIED",
                            color = if (app.granted) Granted else Denied
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestsTab(
    pending: PendingRequest?,
    decide: (Boolean, Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (pending == null) {
            Text("No active root request.", color = Muted)
            return@Column
        }
        Text("Root request", style = MaterialTheme.typography.titleLarge, color = Accent)
        Text("Caller: ${pending.info.fromName} (UID ${pending.info.fromUid})")
        Text("Target: ${pending.info.toName} (UID ${pending.info.toUid})")
        Text("Command: ${pending.info.command}", fontFamily = FontFamily.Monospace)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { decide(true, false) }) { Text("Allow once") }
            Button(onClick = { decide(true, true) }) { Text("Allow always") }
            Button(onClick = { decide(false, false) }) { Text("Deny") }
            Button(onClick = { decide(false, true) }) { Text("Deny forever") }
        }
    }
}

@Composable
private fun LogsTab(logs: List<LogEntry>, showLogs: Boolean) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (!showLogs) {
            Text("Root log view is disabled in Settings.", color = Muted)
            return@Column
        }
        if (logs.isEmpty()) {
            Text("No root decisions recorded yet.", color = Muted)
            return@Column
        }
        LazyColumn {
            items(logs, key = { it.id }) { entry ->
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        "${entry.fromName} → ${entry.toName}",
                        color = if (entry.action.equals("allow", true)) Granted else Denied
                    )
                    Text(
                        entry.command.ifEmpty { "(su)" },
                        fontFamily = FontFamily.Monospace,
                        color = Muted
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    context: Context,
    showSystem: Boolean,
    onShowSystem: (Boolean) -> Unit,
    showLogs: Boolean,
    onShowLogs: (Boolean) -> Unit,
    onNotify: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Show system apps", modifier = Modifier.weight(1f))
            Switch(checked = showSystem, onCheckedChange = onShowSystem)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Show root log", modifier = Modifier.weight(1f))
            Switch(checked = showLogs, onCheckedChange = onShowLogs)
        }
        Button(onClick = onNotify) { Text("Enable request notifications") }
        Text(
            "Package: ${context.packageName}",
            color = Muted,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}
