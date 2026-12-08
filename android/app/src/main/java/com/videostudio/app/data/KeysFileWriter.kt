package com.videostudio.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

/** 3.38: writes KeysFile.template to Download/VideoStudio/VideoStudio-keys.txt and returns its uri (for opening/sharing). */
object KeysFileWriter {
    const val FILE = "VideoStudio-keys.txt"

    fun write(context: Context): Uri? {
        val text = KeysFile.template(context).toByteArray()
        val cr = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/VideoStudio")
            }
            val uri = runCatching { cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return null
            return runCatching { cr.openOutputStream(uri, "wt")!!.use { it.write(text) }; uri }.getOrNull()
        }
        // Older Android: app files dir, shared through the existing FileProvider.
        val dir = java.io.File(context.filesDir, "export").apply { mkdirs() }
        val f = java.io.File(dir, FILE)
        return runCatching { f.writeBytes(text); com.videostudio.app.upload.Share.uri(context, f) }.getOrNull()
    }
}
