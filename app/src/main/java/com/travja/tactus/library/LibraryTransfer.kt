package com.travja.tactus.library

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/** Moves library files in and out of the app through Android's share sheet and file pickers. */
object LibraryTransfer {
    private const val MAX_BYTES = 2 * 1024 * 1024

    /** Open the share sheet with [file] attached, e.g. to text it to someone or save it to Drive. */
    fun share(context: Context, file: LibraryFile) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, LibraryFile.fileName(file.name))
        out.writeText(LibraryFile.encode(file))
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", out)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = LibraryFile.MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Tactus: ${file.name}")
            clipData = ClipData.newRawUri(out.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Share ${file.contents}")
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /** Write [file] to a document the user picked. */
    fun write(context: Context, uri: Uri, file: LibraryFile) {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file")
        stream.bufferedWriter().use { it.write(LibraryFile.encode(file)) }
    }

    /** Read a picked or shared document as text. */
    fun read(context: Context, uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file")
        return stream.use {
            val bytes = it.readNBytesCompat(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) throw ImportException("That file is too big to be a Tactus library.")
            bytes.decodeToString()
        }
    }

    /** The file a VIEW or SEND intent carries, if any. */
    fun uriFrom(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> null
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
