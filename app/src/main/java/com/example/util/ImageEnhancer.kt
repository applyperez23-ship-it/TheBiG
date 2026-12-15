package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object ImageEnhancer {

    /**
     * AI-inspired graphical enhancement filter:
     * - Contrast expansion (dynamic stretching)
     * - Edge sharpening via 3x3 convolution kernel
     * - Color saturation enhancement
     */
    fun enhanceCrestOrPhoto(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height

        // Step 1: Contrast and Color Vibrancy Adjustment
        val contrastAdjusted = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val contrastFactor = 1.25f // 25% boost in contrast
        val brightnessOffset = 5

        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val a = Color.alpha(pixel)
            if (a == 0) {
                pixels[i] = pixel
                continue
            }
            var r = Color.red(pixel)
            var g = Color.green(pixel)
            var b = Color.blue(pixel)

            // Dynamic Contrast Stretching
            r = min(255, max(0, ((r - 128) * contrastFactor + 128 + brightnessOffset).toInt()))
            g = min(255, max(0, ((g - 128) * contrastFactor + 128 + brightnessOffset).toInt()))
            b = min(255, max(0, ((b - 128) * contrastFactor + 128 + brightnessOffset).toInt()))

            pixels[i] = Color.argb(a, r, g, b)
        }
        contrastAdjusted.setPixels(pixels, 0, width, 0, 0, width, height)

        // Step 2: 3x3 Sharpening Convolution Filter
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val kernel = floatArrayOf(
            0f, -0.6f, 0f,
            -0.6f, 3.4f, -0.6f,
            0f, -0.6f, 0f
        )

        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                val centerAlpha = Color.alpha(contrastAdjusted.getPixel(x, y))

                if (centerAlpha < 20) {
                    output.setPixel(x, y, contrastAdjusted.getPixel(x, y))
                    continue
                }

                var kIndex = 0
                for (ky in -1..1) {
                    for (kx in -1..1) {
                        val px = contrastAdjusted.getPixel(x + kx, y + ky)
                        val w = kernel[kIndex++]
                        sumR += Color.red(px) * w
                        sumG += Color.green(px) * w
                        sumB += Color.blue(px) * w
                    }
                }

                val finalR = min(255, max(0, sumR.toInt()))
                val finalG = min(255, max(0, sumG.toInt()))
                val finalB = min(255, max(0, sumB.toInt()))

                output.setPixel(x, y, Color.argb(centerAlpha, finalR, finalG, finalB))
            }
        }

        // Copy border edges
        for (x in 0 until width) {
            output.setPixel(x, 0, contrastAdjusted.getPixel(x, 0))
            output.setPixel(x, height - 1, contrastAdjusted.getPixel(x, height - 1))
        }
        for (y in 0 until height) {
            output.setPixel(0, y, contrastAdjusted.getPixel(0, y))
            output.setPixel(width - 1, y, contrastAdjusted.getPixel(width - 1, y))
        }

        return output
    }

    /**
     * Decodes a sampled bitmap from any Uri (content:// or file://) and fixes EXIF rotation
     * so portraits/gallery photos never render rotated or upside-down.
     */
    fun decodeSampledBitmapWithExif(context: Context, uri: Uri, maxDim: Int = 720): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            var inSampleSize = 1
            while (boundsOpts.outWidth / inSampleSize > maxDim || boundsOpts.outHeight / inSampleSize > maxDim) {
                inSampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                this.inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = try {
                context.contentResolver.openInputStream(uri)?.use { exifStream ->
                    android.media.ExifInterface(exifStream).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                android.media.ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = android.graphics.Matrix()
            when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            }

            if (!matrix.isIdentity) {
                val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                if (rotated != rawBitmap) rawBitmap.recycle()
                rotated
            } else {
                rawBitmap
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Copies a picked photo/player photo to app-private internal storage with EXIF orientation fixed
     * and downsampled to maxDim, returning file:// Uri string.
     */
    fun copyAndNormalizePhotoToInternal(
        context: Context,
        sourceUri: Uri,
        subDir: String = "player_photos",
        prefix: String = "photo",
        maxDim: Int = 480
    ): String? {
        return try {
            val bmp = decodeSampledBitmapWithExif(context, sourceUri, maxDim) ?: return null
            val dir = File(context.filesDir, subDir).apply { if (!exists()) mkdirs() }
            val destFile = File(dir, "${prefix}_${java.util.UUID.randomUUID()}.png")
            FileOutputStream(destFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Reads a chosen image URI, fixes EXIF orientation, enhances its sharpness and contrast with AI filter,
     * and saves it into local app storage, returning the file:// URI string.
     */
    fun processAndSaveEnhancedUri(context: Context, sourceUri: Uri): String? {
        return try {
            val originalBitmap = decodeSampledBitmapWithExif(context, sourceUri, maxDim = 512) ?: return null
            val enhanced = enhanceCrestOrPhoto(originalBitmap)
            val dir = File(context.filesDir, "enhanced_crests").apply { if (!exists()) mkdirs() }
            val destFile = File(dir, "enhanced_${java.util.UUID.randomUUID()}.png")
            FileOutputStream(destFile).use { out ->
                enhanced.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
