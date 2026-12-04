package com.zero.profile001.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.max

internal const val MAX_POST_IMAGES = 9
internal const val MAX_POST_IMAGE_BYTES = 20L * 1024 * 1024

internal fun copyBoundedImage(input: InputStream, output: OutputStream, limit: Long = MAX_POST_IMAGE_BYTES) {
    val buffer = ByteArray(8192)
    var total = 0L
    while (true) {
        val size = input.read(buffer)
        if (size < 0) break
        total += size
        require(total <= limit) { "单张图片不能超过 20 MB。" }
        output.write(buffer, 0, size)
    }
    require(total > 0) { "选中的图片为空。" }
}

internal object CommunityImages {
    fun saveSelected(context: Context, source: Uri): String {
        val directory = File(context.filesDir, "community_images").apply { mkdirs() }
        val original = File.createTempFile("incoming-", ".part", directory)
        val pending = File.createTempFile("encoded-", ".part", directory)
        try {
            context.contentResolver.openInputStream(source)?.use { input ->
                original.outputStream().use { copyBoundedImage(input, it) }
            } ?: error("无法读取图片，请重新选择。")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(original.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "不支持或已损坏的图片，请选择 JPG、PNG 或 WebP。" }
            require(bounds.outWidth.toLong() * bounds.outHeight <= 200_000_000) { "图片尺寸过大，请缩小后重试。" }
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(original)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val scale = max(info.size.width, info.size.height).toFloat() / 1920
                    if (scale > 1f) decoder.setTargetSize((info.size.width / scale).toInt().coerceAtLeast(1), (info.size.height / scale).toInt().coerceAtLeast(1))
                }
            } else {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = 1
                    while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > 1920) inSampleSize *= 2
                }
                val raw = BitmapFactory.decodeFile(original.path, options) ?: error("图片解码失败。")
                val orientation = runCatching { ExifInterface(original.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
                val matrix = Matrix().apply {
                    when (orientation) {
                        2 -> setScale(-1f, 1f)
                        3 -> setRotate(180f)
                        4 -> setScale(1f, -1f)
                        5 -> { setRotate(90f); postScale(-1f, 1f) }
                        6 -> setRotate(90f)
                        7 -> { setRotate(-90f); postScale(-1f, 1f) }
                        8 -> setRotate(-90f)
                    }
                }
                if (matrix.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
            }
            try {
                // Re-encode without location metadata; flatten transparency onto white.
                val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                try {
                    android.graphics.Canvas(flattened).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
                    pending.outputStream().use { check(flattened.compress(Bitmap.CompressFormat.JPEG, 92, it)) { "图片保存失败。" } }
                } finally { flattened.recycle() }
            } finally { bitmap.recycle() }
            val saved = File(directory, UUID.randomUUID().toString() + ".jpg")
            check(pending.renameTo(saved)) { "图片保存失败，请检查剩余空间。" }
            return Uri.fromFile(saved).toString()
        } finally { original.delete(); pending.delete() }
    }

    fun deleteOwned(context: Context, value: String) {
        runCatching {
            val uri = Uri.parse(value)
            if (uri.scheme != "file") return
            val file = File(requireNotNull(uri.path)).canonicalFile
            val root = File(context.filesDir, "community_images").canonicalFile
            if (file.parentFile == root && file.extension == "jpg") file.delete()
        }
    }

    fun thumbnail(context: Context, value: String, maxSize: Int): Bitmap? = runCatching {
        val uri = Uri.parse(value)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > maxSize) inSampleSize *= 2
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }.getOrNull()
}

/** Own imported files until the corresponding post is successfully saved. */
internal class CommunityImageDraft(private val context: Context) {
    private val owned = mutableSetOf<String>()
    private var closed = false
    @Synchronized fun add(uri: String): String? {
        if (closed) { CommunityImages.deleteOwned(context, uri); return null }
        owned += uri
        return uri
    }
    @Synchronized fun remove(uri: String) { if (owned.remove(uri)) CommunityImages.deleteOwned(context, uri) }
    @Synchronized fun publish(uris: List<String>, savePost: () -> Unit) {
        check(!closed) { "发帖窗口已关闭，请重新发布。" }
        savePost()
        owned.removeAll(uris.toSet())
    }
    @Synchronized fun close() { closed = true; owned.forEach { CommunityImages.deleteOwned(context, it) }; owned.clear() }
}
