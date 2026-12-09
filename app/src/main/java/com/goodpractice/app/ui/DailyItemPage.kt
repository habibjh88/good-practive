package com.goodpractice.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.goodpractice.app.data.Attachment
import com.goodpractice.app.data.Attachments
import com.goodpractice.app.data.DailyItem
import com.goodpractice.app.reminders.DailyList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Full page for one daily list item: notes, images and PDF previews, and the "done today" switch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyItemPage(
    item: DailyItem,
    done: Boolean,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Daily list") },
                    navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close") } },
                    actions = {
                        IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Delete") }
                    },
                )
            },
        ) { pad ->
            Column(
                Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                item.remindMin?.let { Text("Every day at ${Fmt.minutes(context, it)}", style = MaterialTheme.typography.bodyMedium) }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Done today", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (done) "Checked. It comes back when the new day starts." else "Stays in notifications until checked.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(checked = done, onCheckedChange = { DailyList.setDone(context, item, it) })
                    }
                }

                if (item.note.isNotBlank()) {
                    SelectionContainer {
                        Text(item.note, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                item.attachments.forEach { a -> AttachmentPreview(a) }

                if (item.note.isBlank() && item.attachments.isEmpty()) {
                    Text(
                        "No notes or files yet. Tap ✏️ to add content, images or PDFs.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** An image, or a PDF's first page, shown on the page. Tap opens it full size in the phone's viewer. */
@Composable
private fun AttachmentPreview(a: Attachment) {
    val context = LocalContext.current
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val bitmap by produceState<Bitmap?>(null, a.file) {
        value = withContext(Dispatchers.IO) { Attachments.preview(context, a, widthPx) }
    }
    val isPdf = a.mime == "application/pdf"
    Column(Modifier.fillMaxWidth().clickable { Attachments.open(context, a) }) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = a.name,
                contentScale = if (isPdf) ContentScale.Crop else ContentScale.FillWidth,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isPdf) Modifier.height(360.dp) else Modifier)
                    .clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                Text(if (isPdf) "📄" else "🖼️", style = MaterialTheme.typography.headlineMedium)
            }
        }
        Text(
            (if (isPdf) "📄 " else "🖼️ ") + a.name + if (isPdf) " · tap to open the full PDF" else " · tap to open",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
