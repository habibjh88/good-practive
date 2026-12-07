package com.goodpractice.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goodpractice.app.blocker.Blocking
import com.goodpractice.app.data.BlockRule
import com.goodpractice.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val DAY_MS = 24 * 60 * 60_000L

/** Common distracting apps, listed even when not installed so they stay blocked after a reinstall. */
private val PRESETS = linkedMapOf(
    "com.google.android.youtube" to "YouTube",
    "com.facebook.katana" to "Facebook",
    "com.facebook.lite" to "Facebook Lite",
    "com.facebook.orca" to "Messenger",
    "com.instagram.android" to "Instagram",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.trill" to "TikTok (Asia)",
    "com.twitter.android" to "X (Twitter)",
)

private data class AppEntry(val pkg: String, val label: String, val installed: Boolean)

@Composable
fun BlockerScreen(resumeTick: Int, openSetup: () -> Unit) {
    val context = LocalContext.current
    val rules by Store.rules.collectAsStateWithLifecycle()
    val serviceOn = remember(resumeTick) { Blocking.isServiceEnabled(context) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }

    var editing by remember { mutableStateOf<BlockRule?>(null) }
    var creating by remember { mutableStateOf(false) }
    var locking by remember { mutableStateOf<BlockRule?>(null) }
    var deleting by remember { mutableStateOf<BlockRule?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!serviceOn) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null)
                            Spacer(Modifier.width(12.dp))
                            Text("Blocking is off. Turn on the accessibility permission in Setup.", Modifier.weight(1f))
                            TextButton(onClick = openSetup) { Text("Setup") }
                        }
                    }
                }
            }
            if (rules.isEmpty()) {
                item {
                    Text(
                        "No schedules yet.\nTap + to block apps, e.g. YouTube and Facebook from 7:00 PM to 10:00 AM.",
                        Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(rules.sortedBy { it.id }, key = { it.id }) { rule ->
                RuleCard(
                    rule = rule,
                    now = now,
                    onToggle = { on ->
                        if (!Store.upsertRule(rule.copy(enabled = on))) toast(context, "Locked. You can't turn it off yet.")
                    },
                    onEdit = { editing = rule },
                    onLock = {
                        if (!serviceOn) toast(context, "Turn on the accessibility permission first.") else locking = rule
                    },
                    onDelete = { deleting = rule },
                )
            }
        }
        FloatingActionButton(
            onClick = { creating = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Default.Add, contentDescription = "Add schedule") }
    }

    if (creating || editing != null) {
        RuleEditor(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { rule ->
                if (Store.upsertRule(rule)) {
                    creating = false; editing = null
                } else {
                    toast(context, "Locked. You can only add apps.")
                }
            },
        )
    }

    locking?.let { rule -> LockDialog(rule, onDismiss = { locking = null }) }

    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete schedule?") },
            text = { Text("\"${rule.name}\" will stop blocking.") },
            confirmButton = {
                TextButton(onClick = {
                    if (!Store.deleteRule(rule.id)) toast(context, "Locked. You can't delete it yet.")
                    deleting = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RuleCard(
    rule: BlockRule,
    now: Long,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onLock: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val locked = rule.isLocked(now)
    val blockingNow = remember(rule, now) { rule.isBlockingNow() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Every day ${Fmt.minutes(context, rule.startMin)} – ${Fmt.minutes(context, rule.endMin)}" +
                            if (blockingNow) " · blocking now" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        rule.packages.joinToString(", ") { labelFor(context, it) },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = rule.enabled, onCheckedChange = onToggle, enabled = !locked)
            }
            if (locked) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Locked until ${Fmt.dateTime(context, rule.lockedUntil)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onLock, enabled = rule.enabled) {
                    Icon(Icons.Default.Lock, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (locked) "Extend lock" else "Lock")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = if (locked) "Add apps" else "Edit") }
                IconButton(onClick = onDelete, enabled = !locked) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
            }
        }
    }
}

@Composable
private fun LockDialog(rule: BlockRule, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var daysText by remember { mutableStateOf("10") }
    val days = daysText.toIntOrNull()
    val valid = days != null && days in 1..BlockRule.MAX_LOCK_DAYS
    val adminOn = remember { Blocking.isAdminActive(context) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, null) },
        title = { Text(if (rule.isLocked()) "Extend lock" else "Lock this schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "For the chosen number of days you will NOT be able to turn off, change the times of, " +
                        "remove apps from, or delete \"${rule.name}\". You can still add more apps. " +
                        "This app's own permission pages will also be closed while the lock lasts. " +
                        "There is no undo.",
                )
                OutlinedTextField(
                    value = daysText,
                    onValueChange = { v -> daysText = v.filter(Char::isDigit).take(2) },
                    label = { Text("Days (1–${BlockRule.MAX_LOCK_DAYS})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !valid,
                )
                if (!adminOn) {
                    Text(
                        "Tip: turn on \"Uninstall shield\" in Setup first, so the app can't simply be uninstalled.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val base = maxOf(System.currentTimeMillis(), rule.lockedUntil)
                val until = base + days!! * DAY_MS
                if (Store.upsertRule(rule.copy(enabled = true, lockedUntil = until))) {
                    toast(context, "Locked until ${Fmt.dateTime(context, until)}")
                }
                onDismiss()
            }) { Text("Lock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditor(initial: BlockRule?, onDismiss: () -> Unit, onSave: (BlockRule) -> Unit) {
    val context = LocalContext.current
    val locked = initial?.isLocked() == true
    val lockedPackages = if (locked) initial!!.packages.toSet() else emptySet()

    var name by remember { mutableStateOf(initial?.name ?: "Night block") }
    var startMin by remember { mutableIntStateOf(initial?.startMin ?: (19 * 60)) }
    var endMin by remember { mutableIntStateOf(initial?.endMin ?: (10 * 60)) }
    var selected by remember { mutableStateOf(initial?.packages?.toSet() ?: emptySet()) }
    var search by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val installed by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) { loadLaunchableApps(context) }
    }
    val entries = remember(installed, selected) {
        val map = linkedMapOf<String, AppEntry>()
        installed.orEmpty().forEach { map[it.pkg] = it }
        PRESETS.forEach { (pkg, label) -> map.putIfAbsent(pkg, AppEntry(pkg, label, installed = false)) }
        selected.forEach { pkg -> map.putIfAbsent(pkg, AppEntry(pkg, pkg, installed = false)) }
        map.values.sortedWith(compareByDescending<AppEntry> { it.pkg in selected }.thenBy { it.label.lowercase() })
    }
    val shown = entries.filter {
        search.isBlank() || it.label.contains(search, ignoreCase = true) || it.pkg.contains(search, ignoreCase = true)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (initial == null) "New schedule" else if (locked) "Add apps (locked)" else "Edit schedule") },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") } },
                    actions = {
                        TextButton(onClick = {
                            error = when {
                                name.isBlank() -> "Give the schedule a name."
                                selected.isEmpty() -> "Pick at least one app."
                                else -> null
                            }
                            if (error == null) {
                                onSave(
                                    BlockRule(
                                        id = initial?.id ?: Store.nextId(),
                                        name = name.trim().take(60),
                                        packages = selected.toList(),
                                        startMin = startMin,
                                        endMin = endMin,
                                        enabled = initial?.enabled ?: true,
                                        lockedUntil = initial?.lockedUntil ?: 0L,
                                    ),
                                )
                            }
                        }) { Text("Save") }
                    },
                )
            },
        ) { pad ->
            LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
                item {
                    Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.size(12.dp))
                    Text("Block every day", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("From")
                        OutlinedButton(enabled = !locked, onClick = {
                            pickTime(context, startMin / 60, startMin % 60) { h, m -> startMin = h * 60 + m }
                        }) { Text(Fmt.minutes(context, startMin)) }
                        Text("to")
                        OutlinedButton(enabled = !locked, onClick = {
                            pickTime(context, endMin / 60, endMin % 60) { h, m -> endMin = h * 60 + m }
                        }) { Text(Fmt.minutes(context, endMin)) }
                    }
                    if (startMin == endMin) {
                        Text("Same start and end = blocked all day.", style = MaterialTheme.typography.bodySmall)
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.size(16.dp))
                    Text("Apps to block (${selected.size} selected)", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it.take(50) },
                        label = { Text("Search apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = manual,
                            onValueChange = { manual = it.trim().take(150) },
                            label = { Text("Or add package name") },
                            placeholder = { Text("com.example.app") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            when {
                                !BlockRule.PACKAGE_REGEX.matches(manual) -> toast(context, "That isn't a valid package name.")
                                manual in excludedPackages(context) -> toast(context, "This app can't be blocked.")
                                else -> { selected = selected + manual; manual = "" }
                            }
                        }) { Text("Add") }
                    }
                    if (installed == null) Text("Loading apps…", Modifier.padding(vertical = 8.dp))
                    }
                }
                items(shown, key = { it.pkg }) { app ->
                    val mustKeep = app.pkg in lockedPackages
                    Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !mustKeep) {
                                selected = if (app.pkg in selected) selected - app.pkg else selected + app.pkg
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = app.pkg in selected,
                            enabled = !mustKeep,
                            onCheckedChange = { on -> selected = if (on) selected + app.pkg else selected - app.pkg },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(app.label)
                            Text(
                                app.pkg + if (app.installed) "" else " · not installed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HorizontalDivider()
                    }
                }
            }
        }
    }
}

/** This app, Settings and the home screen are never blockable (blocking them could trap the phone). */
private fun excludedPackages(context: Context): Set<String> {
    val home = context.packageManager
        .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName
    return setOfNotNull(context.packageName, "com.android.settings", "com.android.systemui", home)
}

private fun loadLaunchableApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val excluded = excludedPackages(context)
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .distinctBy { it.first }
        .filter { it.first !in excluded }
        .map { (pkg, label) -> AppEntry(pkg, label, installed = true) }
}

private fun labelFor(context: Context, pkg: String): String = try {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (_: PackageManager.NameNotFoundException) {
    PRESETS[pkg] ?: pkg
}

private fun toast(context: Context, msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
