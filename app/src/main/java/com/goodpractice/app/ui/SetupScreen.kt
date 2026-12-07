package com.goodpractice.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goodpractice.app.blocker.Blocking
import com.goodpractice.app.data.Store
import com.goodpractice.app.reminders.Notifier

@Composable
fun SetupScreen(resumeTick: Int) {
    val context = LocalContext.current
    var localTick by remember { mutableIntStateOf(0) }
    val key = resumeTick + localTick
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { localTick++ }

    val notifOk = remember(key) { Notifier.canNotify(context) }
    val exactOk = remember(key) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }
    val serviceOk = remember(key) { Blocking.isServiceEnabled(context) }
    val adminOk = remember(key) { Blocking.isAdminActive(context) }
    val batteryOk = remember(key) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SetupItem(
            title = "Notifications",
            body = "Needed to show your plan reminders.",
            ok = notifOk,
            action = "Allow",
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                open(context, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SetupItem(
                title = "Exact alarms",
                body = "Makes reminders ring at the exact minute.",
                ok = exactOk,
                action = "Allow",
            ) { open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
        }
        SetupItem(
            title = "App blocker (accessibility)",
            body = "Needed to close blocked apps. In the list, open \"Good Practice blocker\" and turn it on.\n" +
                "Android 13+: if it says \"Restricted setting\", tap \"App info\" below, then ⋮ → " +
                "\"Allow restricted settings\", and try again.",
            ok = serviceOk,
            action = "Open",
        ) { open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        SetupItem(
            title = "Uninstall shield",
            body = "While a schedule is locked, the app can't be uninstalled without first switching this off, " +
                "and that page is closed during the lock.",
            ok = adminOk,
            action = if (adminOk) "Turn off" else "Turn on",
            showActionWhenOk = true,
        ) {
            if (adminOk) {
                if (!Blocking.removeAdmin(context)) {
                    Toast.makeText(context, "A schedule is locked. You can't turn this off yet.", Toast.LENGTH_SHORT).show()
                }
                localTick++
            } else {
                open(
                    context,
                    Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Blocking.adminComponent(context))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Protects your locked block schedules from being removed."),
                )
            }
        }
        SetupItem(
            title = "Battery: unrestricted",
            body = "Stops Android (especially Xiaomi, Oppo, Vivo, Samsung) from killing reminders and the blocker. " +
                "Also allow \"Autostart\" in your phone's settings if it has that option.",
            ok = batteryOk,
            action = "Open",
        ) { requestBattery(context) }
        OutlinedButton(onClick = {
            open(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }) { Text("App info") }
        if (Store.anyLockActive()) {
            Text(
                "A schedule is locked: this app's App info, accessibility and uninstall pages close automatically until it ends.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SetupItem(
    title: String,
    body: String,
    ok: Boolean,
    action: String,
    showActionWhenOk: Boolean = false,
    onAction: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = if (ok) "On" else "Off",
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (!ok || showActionWhenOk) OutlinedButton(onClick = onAction) { Text(action) }
            }
            Text(body, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@SuppressLint("BatteryLife") // personal reminder/blocker app: needs to survive in the background
private fun requestBattery(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    if (!open(context, direct, quiet = true)) open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
}

private fun open(context: Context, intent: Intent, quiet: Boolean = false): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    if (!quiet) Toast.makeText(context, "This phone doesn't have that settings page.", Toast.LENGTH_SHORT).show()
    false
}
