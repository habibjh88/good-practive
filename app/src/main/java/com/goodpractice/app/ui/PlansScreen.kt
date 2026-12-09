package com.goodpractice.app.ui

import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goodpractice.app.data.Plan
import com.goodpractice.app.data.Repeat
import com.goodpractice.app.data.Store
import com.goodpractice.app.reminders.Reminders
import java.util.Calendar

private const val MAX_TITLE = 100
private const val MAX_NOTE = 500

@Composable
fun PlansScreen() {
    val context = LocalContext.current
    val plans by Store.plans.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Plan?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Plan?>(null) }

    val sorted = plans.sortedWith(
        compareByDescending<Plan> { it.ringing }.thenByDescending { it.enabled }.thenBy { it.remindAt },
    )

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "daily") { DailyListSection() }
            item(key = "plans-header") {
                Column(Modifier.padding(top = 8.dp)) {
                    Text("Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (sorted.isEmpty()) {
                        Text(
                            "One-time or daily reminders. Tap + to add one, e.g. \"Study\" at 7:00 PM.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            items(sorted, key = { it.id }) { plan ->
                PlanCard(
                    plan = plan,
                    onToggle = { on ->
                        if (!Reminders.setEnabled(context, plan, on)) {
                            Toast.makeText(context, "That time has passed. Pick a new time.", Toast.LENGTH_SHORT).show()
                            editing = plan
                        }
                    },
                    onStop = { Reminders.stopAlert(context, plan) },
                    onEdit = { editing = plan },
                    onDelete = { deleting = plan },
                )
            }
        }
        FloatingActionButton(
            onClick = { creating = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Default.Add, contentDescription = "Add plan") }
    }

    if (creating || editing != null) {
        val old = editing
        PlanEditor(
            initial = old,
            onDismiss = { creating = false; editing = null },
            onSave = { plan ->
                Reminders.save(context, plan, old)
                Store.plan(plan.id)?.takeIf { it.hasUpcoming() }?.let { saved ->
                    val inText = DateUtils.getRelativeTimeSpanString(
                        saved.remindAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                    )
                    Toast.makeText(
                        context, "Reminder set: ${Fmt.dateTime(context, saved.remindAt)} ($inText)", Toast.LENGTH_LONG,
                    ).show()
                }
                creating = false; editing = null
            },
        )
    }

    deleting?.let { plan ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete plan?") },
            text = { Text("\"${plan.title}\" and its reminder will be removed.") },
            confirmButton = { TextButton(onClick = { Reminders.delete(context, plan); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PlanCard(
    plan: Plan,
    onToggle: (Boolean) -> Unit,
    onStop: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val colors = if (plan.ringing) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(plan.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val next = when {
                        plan.ringing -> "Ringing since ${Fmt.time(context, plan.lastFiredAt)}"
                        plan.hasUpcoming() -> "Next: ${Fmt.dateTime(context, plan.remindAt)}"
                        plan.enabled -> "Done"
                        else -> "Off · ${Fmt.dateTime(context, plan.remindAt)}"
                    }
                    Text(next, style = MaterialTheme.typography.bodyMedium)
                    val extra = buildList {
                        if (plan.repeat == Repeat.DAILY) add("Daily")
                        plan.endAt?.let { add("Ends ${Fmt.dateTime(context, it)}") }
                    }
                    if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    if (plan.note.isNotBlank()) {
                        Text(plan.note, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    }
                }
                Switch(checked = plan.enabled, onCheckedChange = onToggle)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (plan.ringing) {
                    Button(onClick = onStop) {
                        Icon(Icons.Default.Notifications, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop alert")
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanEditor(initial: Plan?, onDismiss: () -> Unit, onSave: (Plan) -> Unit) {
    val context = LocalContext.current
    val defaultTime = remember {
        Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var remindAt by remember { mutableLongStateOf(initial?.remindAt ?: defaultTime) }
    var hasEnd by remember { mutableStateOf(initial?.endAt != null) }
    var endAt by remember { mutableLongStateOf(initial?.endAt ?: (remindAt + 60 * 60_000L)) }
    var repeat by remember { mutableStateOf(initial?.repeat ?: Repeat.ONCE) }
    var error by remember { mutableStateOf<String?>(null) }

    fun setDate(base: Long, y: Int, m: Int, d: Int) = Calendar.getInstance().apply {
        timeInMillis = base; set(y, m, d)
    }.timeInMillis

    fun setTime(base: Long, h: Int, min: Int) = Calendar.getInstance().apply {
        timeInMillis = base; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun hm(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.let { it.get(Calendar.HOUR_OF_DAY) to it.get(Calendar.MINUTE) }

    val today = remember {
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New plan" else "Edit plan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(MAX_TITLE) },
                    label = { Text("What to do") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(MAX_NOTE) },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Remind me", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        pickDate(context, remindAt, today) { y, m, d -> remindAt = setDate(remindAt, y, m, d) }
                    }) { Text(Fmt.date(context, remindAt)) }
                    OutlinedButton(onClick = {
                        val (h, m) = hm(remindAt)
                        pickTime(context, h, m) { nh, nm -> remindAt = setTime(remindAt, nh, nm) }
                    }) { Text(Fmt.time(context, remindAt)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = repeat == Repeat.ONCE, onClick = { repeat = Repeat.ONCE }, label = { Text("Once") })
                    FilterChip(selected = repeat == Repeat.DAILY, onClick = { repeat = Repeat.DAILY }, label = { Text("Every day") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = hasEnd, onCheckedChange = { hasEnd = it })
                    Text(if (repeat == Repeat.DAILY) "End date (stop repeating after)" else "End time")
                }
                if (hasEnd) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            pickDate(context, endAt, today) { y, m, d -> endAt = setDate(endAt, y, m, d) }
                        }) { Text(Fmt.date(context, endAt)) }
                        OutlinedButton(onClick = {
                            val (h, m) = hm(endAt)
                            pickTime(context, h, m) { nh, nm -> endAt = setTime(endAt, nh, nm) }
                        }) { Text(Fmt.time(context, endAt)) }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val now = System.currentTimeMillis()
                val t = title.trim()
                error = when {
                    t.isEmpty() -> "Please write what to do."
                    repeat == Repeat.ONCE && remindAt <= now -> "Pick a time in the future."
                    hasEnd && endAt <= remindAt -> "End must be after the reminder time."
                    else -> null
                }
                if (error == null) {
                    onSave(
                        Plan(
                            id = initial?.id ?: Store.nextId(),
                            title = t,
                            note = note.trim(),
                            remindAt = remindAt,
                            endAt = if (hasEnd) endAt else null,
                            repeat = repeat,
                            enabled = true,
                            ringing = initial?.ringing ?: false,
                            lastFiredAt = initial?.lastFiredAt ?: 0L,
                        ),
                    )
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
