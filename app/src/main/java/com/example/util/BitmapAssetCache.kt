package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Thread-safe image loader & cache keyed strictly by immutable identity:
 * `"$ownerType:$ownerId:$assetHash"`
 *
 * Guarantees:
 * - Zero cross-wired crests/photos across teams or players
 * - Correct EXIF orientation normalization
 * - Downsampled decoding via `inSampleSize` to prevent OOM
 * - Defensive bitmap copies returned to callers so external `.recycle()` never corrupts cache
 */
object BitmapAssetCache {

    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024 // 16 MB

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount
        }
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun sha256ForUri(context: Context, uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val bytes = readBytesForUri(context, uriString) ?: return null
            if (bytes.isEmpty()) null else sha256(bytes)
        } catch (_: Exception) {
            null
        }
    }

    fun readBytesForUri(context: Context, uriString: String?): ByteArray? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } else {
                val path = if (uri.scheme == "file") uri.path else uriString
                val file = if (!path.isNullOrBlank()) File(path) else return null
                if (file.exists() && file.canRead()) file.readBytes() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun loadDefensiveCopy(
        context: Context,
        ownerType: String,
        ownerId: Long,
        uriString: String?,
        maxDimPx: Int = 512
    ): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        val fileHash = computeQuickKeyHash(context, uriString)
        val cacheKey = "$ownerType:$ownerId:$fileHash:$maxDimPx"

        synchronized(cache) {
            val cached = cache.get(cacheKey)
            if (cached != null && !cached.isRecycled) {
                return cached.copy(cached.config ?: Bitmap.Config.ARGB_8888, false)
            }
        }

        val decoded = decodeSampledWithExif(context, uriString, maxDimPx) ?: return null
        synchronized(cache) {
            cache.put(cacheKey, decoded)
            return decoded.copy(decoded.config ?: Bitmap.Config.ARGB_8888, false)
        }
    }

    fun evictOwner(ownerType: String, ownerId: Long) {
        val prefix = "$ownerType:$ownerId:"
        synchronized(cache) {
            val keys = cache.snapshot().keys.filter { it.startsWith(prefix) }
            keys.forEach { cache.remove(it) }
        }
    }

    fun clear() {
        synchronized(cache) {
            cache.evictAll()
        }
    }

    private fun computeQuickKeyHash(context: Context, uriString: String): String {
        val uri = Uri.parse(uriString)
        return if (uri.scheme == "file" || uri.scheme == null) {
            val path = uri.path ?: uriString
            val file = File(path)
            if (file.exists()) {
                "${file.length()}_${file.lastModified()}_${sha256(path.toByteArray()).take(10)}"
            } else {
                sha256(uriString.toByteArray()).take(16)
            }
        } else {
            sha256ForUri(context, uriString)?.take(16) ?: sha256(uriString.toByteArray()).take(16)
        }
    }

    fun decodeSampledWithExif(
        context: Context,
        uriString: String,
        maxDimPx: Int = 512
    ): Bitmap? {
        return try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var inSampleSize = 1
            while (bounds.outWidth / inSampleSize > maxDimPx || bounds.outHeight / inSampleSize > maxDimPx) {
                inSampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = openStream(context, uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val rotation = readExifRotationDegrees(context, uri)
            if (rotation == 0f) {
                raw
            } else {
                val matrix = Matrix().apply { postRotate(rotation) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (rotated !== raw) raw.recycle()
                rotated
            }
        } catch (_: Exception) {
            null
        }
    }

    fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            val exif = if (uri.scheme == "file" || uri.scheme == null) {
                val path = uri.path ?: return 0f
                val file = File(path)
                if (!file.exists()) return 0f
                ExifInterface(file.absolutePath)
            } else {
                context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) } ?: return 0f
            }
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (_: Exception) {
            0f
        }
    }

    fun copyUriWithExifToInternal(
        context: Context,
        uri: Uri,
        subDir: String,
        prefix: String,
        maxDimPx: Int = 512,
        cropZoom: Float = 1f,
        cropOffsetX: Float = 0f,
        cropOffsetY: Float = 0f,
        cropRotation: Float = 0f
    ): String? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }

            val dir = File(context.filesDir, subDir).apply { if (!exists()) mkdirs() }
            val destFile = File(dir, "${prefix}_${java.util.UUID.randomUUID()}.png")
            val bmp = decodeSampledWithExif(context, uri.toString(), maxDimPx) ?: return null

            val finalBmp = if (cropZoom != 1f || cropOffsetX != 0f || cropOffsetY != 0f || cropRotation != 0f) {
                applyTransformCrop(bmp, maxDimPx.coerceAtMost(512), cropZoom, cropOffsetX, cropOffsetY, cropRotation)
            } else {
                bmp
            }

            FileOutputStream(destFile).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            if (finalBmp !== bmp) finalBmp.recycle()
            bmp.recycle()
            Uri.fromFile(destFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun applyTransformCrop(
        src: Bitmap,
        outputSize: Int,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        rotationDeg: Float
    ): Bitmap {
        val out = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val baseScale = maxOf(outputSize.toFloat() / src.width, outputSize.toFloat() / src.height)
        val matrix = Matrix().apply {
            postTranslate(-src.width / 2f, -src.height / 2f)
            postRotate(rotationDeg)
            postScale(baseScale * zoom.coerceIn(0.5f, 4f), baseScale * zoom.coerceIn(0.5f, 4f))
            postTranslate(outputSize / 2f + offsetX * outputSize, outputSize / 2f + offsetY * outputSize)
        }
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    private fun openStream(context: Context, uri: Uri) =
        if (uri.scheme == "file" || uri.scheme == null) {
            val f = File(uri.path ?: "")
            if (f.exists()) f.inputStream() else null
        } else {
            context.contentResolver.openInputStream(uri)
        }
}
