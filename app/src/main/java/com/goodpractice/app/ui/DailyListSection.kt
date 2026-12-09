package com.goodpractice.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goodpractice.app.data.Attachment
import com.goodpractice.app.data.Attachments
import com.goodpractice.app.data.CutoffMode
import com.goodpractice.app.data.DailyItem
import com.goodpractice.app.data.DayClock
import com.goodpractice.app.data.DaySettings
import com.goodpractice.app.data.Store
import com.goodpractice.app.reminders.DailyList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import kotlin.math.round

private const val MAX_ITEM_TITLE = 80
private const val MAX_FILES = 10
private const val MAX_NOTE = 5000

/** The daily list card at the top of the Plans tab. */
@Composable
fun DailyListSection() {
    val context = LocalContext.current
    val items by Store.daily.collectAsStateWithLifecycle()
    val settings by Store.daySettings.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }

    var editing by remember { mutableStateOf<DailyItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DailyItem?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    val openId by Nav.openDailyItem.collectAsStateWithLifecycle()

    val dayKey = DayClock.dayKey(now, settings)
    val start = DayClock.dayStart(now, settings)
    val ordered = items.sortedWith(
        compareBy<DailyItem> { it.doneKey == dayKey }
            .thenBy { it.remindMin == null }
            .thenBy { it.remindMin?.let { m -> DayClock.occurrence(start, m) } ?: 0L },
    )
    val doneCount = items.count { it.doneKey == dayKey }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Daily list", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (items.isEmpty()) "Repeats every day. Stays in notifications until done."
                        else "$doneCount of ${items.size} done today",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { creating = true }) { Icon(Icons.Default.Add, contentDescription = "Add to daily list") }
            }
            if (items.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { doneCount.toFloat() / items.size },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
            ordered.forEach { item ->
                val done = item.doneKey == dayKey
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = done, onCheckedChange = { DailyList.setDone(context, item, it) })
                    Column(Modifier.weight(1f).clickable { Nav.openDailyItem.value = item.id }.padding(vertical = 6.dp)) {
                        Text(
                            item.title,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        val sub = listOfNotNull(
                            item.remindMin?.let { Fmt.minutes(context, it) },
                            "📝".takeIf { item.note.isNotBlank() },
                            item.attachments.size.takeIf { it > 0 }?.let { "📎 $it" },
                        )
                        if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open",
                        modifier = Modifier.clickable { Nav.openDailyItem.value = item.id },
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Row(Modifier.fillMaxWidth().clickable { showSettings = true }.padding(vertical = 4.dp)) {
                Text(
                    "New day starts: ${cutoffLabel(context, settings, now)}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Text("Change", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    openId?.let { id ->
        val item = items.firstOrNull { it.id == id }
        if (item == null) {
            LaunchedEffect(id) { Nav.openDailyItem.value = null } // deleted meanwhile
        } else {
            DailyItemPage(
                item = item,
                done = item.doneKey == dayKey,
                onClose = { Nav.openDailyItem.value = null },
                onEdit = { editing = item },
                onDelete = { deleting = item },
            )
        }
    }

    if (creating || editing != null) {
        DailyItemEditor(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { item -> DailyList.save(context, item); creating = false; editing = null },
        )
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove from daily list?") },
            text = { Text("\"${item.title}\" will no longer repeat every day.") },
            confirmButton = {
                TextButton(onClick = {
                    DailyList.delete(context, item)
                    deleting = null
                    Nav.openDailyItem.value = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    if (showSettings) DaySettingsDialog(settings, onDismiss = { showSettings = false })
}

private fun cutoffLabel(context: Context, s: DaySettings, now: Long): String {
    val next = Fmt.time(context, DayClock.nextCutoff(now, s))
    return when {
        s.mode == CutoffMode.FIXED -> "every day at ${Fmt.minutes(context, s.fixedMin)}"
        s.lat == null -> "at sunset (location not set, using ${Fmt.minutes(context, DaySettings.FALLBACK_MIN)})"
        else -> "at sunset (next: $next)"
    }
}

@Composable
private fun DailyItemEditor(initial: DailyItem?, onDismiss: () -> Unit, onSave: (DailyItem) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var hasTime by remember { mutableStateOf(initial?.remindMin != null) }
    var minute by remember { mutableIntStateOf(initial?.remindMin ?: (20 * 60)) }
    var error by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf(initial?.attachments ?: emptyList()) }
    var added by remember { mutableStateOf(emptyList<Attachment>()) }   // copied in this dialog
    var removed by remember { mutableStateOf(emptyList<Attachment>()) } // saved before, removed now
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { Attachments.import(context, uri) }
            importing = false
            result
                .onSuccess { a -> files = files + a; added = added + a }
                .onFailure { e ->
                    val msg = if (e is IllegalStateException) e.message else null
                    Toast.makeText(context, msg ?: "Couldn't add that file.", Toast.LENGTH_LONG).show()
                }
        }
    }

    /** Cancel: throw away files copied in this dialog; keep the saved ones. */
    val cancel = {
        added.forEach { Attachments.delete(context, it) }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(if (initial == null) "Add to daily list" else "Edit item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(MAX_ITEM_TITLE) },
                    label = { Text("What to do every day") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(MAX_NOTE) },
                    label = { Text("Notes / content (optional)") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hasTime, onCheckedChange = { hasTime = it })
                    Text("Ring at a time", Modifier.weight(1f))
                    if (hasTime) {
                        OutlinedButton(onClick = {
                            pickTime(context, minute / 60, minute % 60) { h, m -> minute = h * 60 + m }
                        }) { Text(Fmt.minutes(context, minute)) }
                    }
                }
                Text(
                    "The list notification shows all unfinished items from the start of the day. " +
                        "With a time, it also rings then.",
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider()
                Text("Details (images or PDF)", style = MaterialTheme.typography.labelLarge)
                files.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (a.mime == "application/pdf") "📄 " else "🖼️ ") + a.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).clickable { Attachments.open(context, a) }.padding(vertical = 6.dp),
                        )
                        IconButton(onClick = {
                            files = files - a
                            if (a in added) {
                                Attachments.delete(context, a)
                                added = added - a
                            } else {
                                removed = removed + a
                            }
                        }) { Icon(Icons.Default.Close, contentDescription = "Remove ${a.name}") }
                    }
                }
                OutlinedButton(
                    enabled = !importing && files.size < MAX_FILES,
                    onClick = { picker.launch(Attachments.PICKER_TYPES) },
                ) {
                    Text(
                        when {
                            importing -> "Adding…"
                            files.size >= MAX_FILES -> "Up to $MAX_FILES files"
                            else -> "Add image or PDF"
                        },
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                if (t.isEmpty()) {
                    error = "Please write what to do."
                } else {
                    onSave(
                        DailyItem(
                            id = initial?.id ?: Store.nextId(),
                            title = t,
                            remindMin = if (hasTime) minute else null,
                            note = note.trim(),
                            doneKey = initial?.doneKey,
                            attachments = files,
                        ),
                    )
                    removed.forEach { Attachments.delete(context, it) }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

@Composable
private fun DaySettingsDialog(current: DaySettings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(current.mode) }
    var fixedMin by remember { mutableIntStateOf(current.fixedMin) }
    var latText by remember { mutableStateOf(current.lat?.toString().orEmpty()) }
    var lonText by remember { mutableStateOf(current.lon?.toString().orEmpty()) }
    var locating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun applyLocation(loc: Location?) {
        locating = false
        if (loc == null) {
            Toast.makeText(context, "Couldn't get your location. Turn on Location, or type it in.", Toast.LENGTH_LONG).show()
        } else {
            // About 1 km precision: plenty for sunset, and stores less about where you are.
            latText = round2(loc.latitude)
            lonText = round2(loc.longitude)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            locating = true
            currentLocation(context, ::applyLocation)
        } else {
            Toast.makeText(context, "No location permission. You can type your location instead.", Toast.LENGTH_LONG).show()
        }
    }

    val lat = latText.trim().toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
    val lon = lonText.trim().toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
    val preview = DaySettings(mode, fixedMin, lat, lon)
    val todayCutoff = remember(preview) { DayClock.cutoffOn(Calendar.getInstance(), preview) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("When does a new day start?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "At this time every item is unchecked again and the list comes back in notifications.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = CutoffMode.SUNSET }) {
                    RadioButton(selected = mode == CutoffMode.SUNSET, onClick = { mode = CutoffMode.SUNSET })
                    Text("At sunset (changes every day)")
                }
                if (mode == CutoffMode.SUNSET) {
                    Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Sunset is calculated on your phone from your approximate location. " +
                                "Your location is never sent anywhere.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(enabled = !locating, onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                locating = true
                                currentLocation(context, ::applyLocation)
                            } else {
                                permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        }) { Text(if (locating) "Finding you…" else "Use my location") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = latText,
                                onValueChange = { latText = it.take(12) },
                                label = { Text("Latitude") },
                                singleLine = true,
                                isError = latText.isNotBlank() && lat == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = lonText,
                                onValueChange = { lonText = it.take(12) },
                                label = { Text("Longitude") },
                                singleLine = true,
                                isError = lonText.isNotBlank() && lon == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = CutoffMode.FIXED }) {
                    RadioButton(selected = mode == CutoffMode.FIXED, onClick = { mode = CutoffMode.FIXED })
                    Text("At a fixed time", Modifier.weight(1f))
                    if (mode == CutoffMode.FIXED) {
                        OutlinedButton(onClick = {
                            pickTime(context, fixedMin / 60, fixedMin % 60) { h, m -> fixedMin = h * 60 + m }
                        }) { Text(Fmt.minutes(context, fixedMin)) }
                    }
                }
                Text(
                    "Today's new day starts at ${Fmt.time(context, todayCutoff)}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val bothBlank = latText.isBlank() && lonText.isBlank()
                error = if (mode == CutoffMode.SUNSET && !bothBlank && (lat == null || lon == null)) {
                    "Latitude must be -90 to 90 and longitude -180 to 180."
                } else {
                    null
                }
                if (error == null) {
                    Store.saveDaySettings(preview)
                    DailyList.check(context, fromAlarm = false)
                    onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun round2(v: Double) = String.format(Locale.US, "%.2f", v)

/** Last known approximate location, or one fresh fix. Calls back on the main thread. */
@SuppressLint("MissingPermission") // only called after ACCESS_COARSE_LOCATION is granted
private fun currentLocation(context: Context, onResult: (Location?) -> Unit) {
    val lm = context.getSystemService(LocationManager::class.java)
    val last = lm.getProviders(true)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    if (last != null) return onResult(last)
    val provider = when {
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        else -> return onResult(null)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        lm.getCurrentLocation(provider, null, context.mainExecutor) { onResult(it) }
    } else {
        @Suppress("DEPRECATION")
        lm.requestSingleUpdate(provider, LocationListener { onResult(it) }, Looper.getMainLooper())
    }
}
