package com.zero.profile001.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.Locale

internal fun archiveOfflineManual(context: Context, source: Uri, displayName: String): Uri {
    val resolver = context.contentResolver
    val originalExtension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val mimeExtension = runCatching { resolver.getType(source) }.getOrNull()
        ?.takeUnless { it == "application/octet-stream" }
        ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    val extension = sequenceOf(mimeExtension, originalExtension)
        .filterNotNull()
        .firstOrNull { it.matches(Regex("[a-z0-9]{1,10}")) }
        ?: "dat"
    val directory = File(context.filesDir, "offline_manuals")
    val attachment = resolver.openInputStream(source)?.use { writeOfflineAttachment(directory, it, extension) }
        ?: throw IOException("Unable to open the selected attachment")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", attachment, displayName)
}

internal fun writeOfflineAttachment(directory: File, source: InputStream, extension: String): File {
    require(extension.matches(Regex("[a-z0-9]{1,10}")))
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException("Unable to create the attachment directory")
    }
    val pending = File.createTempFile("manual-", ".part", directory)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytesCopied = pending.outputStream().use { DigestInputStream(source, digest).copyTo(it) }
        if (bytesCopied == 0L) throw IOException("The selected attachment is empty")
        val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val saved = File(directory, "$hash.$extension")
        if (!saved.isFile && !pending.renameTo(saved) && !saved.isFile) {
            throw IOException("Unable to save the offline attachment")
        }
        return saved
    } finally {
        pending.delete()
    }
}
