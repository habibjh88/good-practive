package com.goodpractice.app.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/** An image or PDF attached to a daily list item, stored as a private copy inside the app. */
data class Attachment(
    /** Generated file name in [Attachments.dir], e.g. "3f1c…-….pdf". Never user-supplied. */
    val file: String,
    /** Original file name, for display only. */
    val name: String,
    val mime: String,
)

object Attachments {
    const val MAX_BYTES = 20L * 1024 * 1024
    private val FILE_NAME = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.[a-z]{3,4}$")

    /** Allowed types and the extension used for the private copy. */
    private val ALLOWED = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "application/pdf" to "pdf",
    )
    val PICKER_TYPES = arrayOf("image/*", "application/pdf")

    fun isValidFileName(name: String) = FILE_NAME.matches(name)

    private fun dir(context: Context) = File(context.filesDir, "attachments").apply { mkdirs() }

    /** Copies a picked file into private storage. Runs on a background thread. */
    fun import(context: Context, uri: Uri): Result<Attachment> = runCatching {
        val cr = context.contentResolver
        val mime = cr.getType(uri)?.lowercase()
        val ext = ALLOWED[mime] ?: error("Only images (JPG, PNG, WebP, HEIC, GIF) and PDF files can be added.")
        var displayName = "file.$ext"
        var size = -1L
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { displayName = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        if (size > MAX_BYTES) error("That file is larger than 20 MB.")

        val target = File(dir(context), "${UUID.randomUUID()}.$ext")
        try {
            val input = cr.openInputStream(uri) ?: error("Couldn't read that file.")
            input.use { inp ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) error("That file is larger than 20 MB.")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (!contentMatches(target, mime!!)) error("That file doesn't look like a real image or PDF.")
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
        Attachment(file = target.name, name = cleanName(displayName), mime = mime!!)
    }

    /** The private copy, or null if the stored name is not one we generated. */
    fun file(context: Context, a: Attachment): File? =
        if (isValidFileName(a.file)) File(dir(context), a.file).takeIf { it.exists() } else null

    /**
     * A preview bitmap no wider than [maxWidth]: the image itself, or the first page of a PDF.
     * Runs on a background thread; null if it can't be shown.
     */
    fun preview(context: Context, a: Attachment, maxWidth: Int): Bitmap? = runCatching {
        val f = file(context, a) ?: return null
        if (a.mime == "application/pdf") {
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { pdf ->
                    if (pdf.pageCount == 0) return null
                    pdf.openPage(0).use { page ->
                        val w = maxWidth.coerceAtMost(1600)
                        val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(1, 4000)
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { decoder, info, _ ->
                val w = info.size.width
                if (w > maxWidth) decoder.setTargetSampleSize((w / maxWidth).coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()

    fun delete(context: Context, a: Attachment) {
        if (isValidFileName(a.file)) File(dir(context), a.file).delete()
    }

    fun open(context: Context, a: Attachment) {
        if (!isValidFileName(a.file)) return
        val file = File(dir(context), a.file)
        if (!file.exists()) {
            Toast.makeText(context, "This file is missing.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, a.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app on this phone can open this file.", Toast.LENGTH_SHORT).show()
        }
    }

    /** Checks the first bytes, so a renamed file of another type is refused. */
    private fun contentMatches(file: File, mime: String): Boolean {
        val head = ByteArray(12)
        val n = file.inputStream().use { it.read(head) }
        if (n < 4) return false
        fun at(i: Int, vararg b: Int) = b.withIndex().all { (k, v) -> i + k < n && (head[i + k].toInt() and 0xFF) == v }
        return when (mime) {
            "application/pdf" -> at(0, 0x25, 0x50, 0x44, 0x46) // %PDF
            "image/png" -> at(0, 0x89, 0x50, 0x4E, 0x47)
            "image/jpeg" -> at(0, 0xFF, 0xD8, 0xFF)
            "image/gif" -> at(0, 0x47, 0x49, 0x46, 0x38) // GIF8
            "image/webp" -> at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50) // RIFF....WEBP
            "image/heic", "image/heif" -> at(4, 0x66, 0x74, 0x79, 0x70) // ....ftyp
            else -> false
        }
    }

    private fun cleanName(name: String): String =
        name.filter { it >= ' ' && it != '/' && it != '\\' }.trim().take(80).ifEmpty { "file" }
}
