package com.phoesai.waifuagent.data.ai

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ImageEncodeResult {
    data class Success(val image: EncodedImage) : ImageEncodeResult
    data class Failure(val message: String) : ImageEncodeResult
}

/**
 * Downsamples and JPEG-encodes a Photo Picker image URI safely on [Dispatchers.IO].
 * Bounds longest edge to [MAX_EDGE_PX] and total JPEG bytes to [MAX_JPEG_BYTES] for 8 GB RAM
 * devices and free-tier multimodal payload limits.
 */
object ImageEncoder {
    private const val TAG = "ImageEncoder"
    private const val MAX_EDGE_PX = 1280
    private const val DEFAULT_QUALITY = 82
    private const val FALLBACK_QUALITY = 65
    private const val MAX_JPEG_BYTES = 3_000_000

    suspend fun encodeForGemini(
        resolver: ContentResolver,
        uri: Uri,
    ): ImageEncodeResult = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@withContext ImageEncodeResult.Failure("Selected image could not be opened.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@withContext ImageEncodeResult.Failure("Selected file is not a readable image.")
            }

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val sampled = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext ImageEncodeResult.Failure("Could not decode image data.")

            val finalBitmap = scaleDownIfNeeded(sampled, MAX_EDGE_PX)
            try {
                var jpegBytes = compressJpeg(finalBitmap, DEFAULT_QUALITY)
                if (jpegBytes.size > MAX_JPEG_BYTES) {
                    jpegBytes = compressJpeg(finalBitmap, FALLBACK_QUALITY)
                }
                if (jpegBytes.size > MAX_JPEG_BYTES) {
                    return@withContext ImageEncodeResult.Failure(
                        "Image is too large (${jpegBytes.size / 1024} KB after compression; max ${MAX_JPEG_BYTES / 1024} KB).",
                    )
                }
                val encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
                ImageEncodeResult.Success(
                    EncodedImage(
                        base64 = encoded,
                        mimeType = "image/jpeg",
                        width = finalBitmap.width,
                        height = finalBitmap.height,
                        byteSize = jpegBytes.size,
                    ),
                )
            } finally {
                if (finalBitmap !== sampled) finalBitmap.recycle()
                sampled.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory encoding image", e)
            ImageEncodeResult.Failure("Not enough memory to process this image. Choose a smaller one.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encode image", e)
            ImageEncodeResult.Failure("Could not read image (${e.javaClass.simpleName}).")
        }
    }

    /** Decodes a small thumbnail bitmap for chat bubble display. */
    suspend fun decodeThumbnail(
        resolver: ContentResolver,
        uri: Uri,
        maxEdgePx: Int = 256,
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: return@withContext null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
            }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail decode failed (${e.javaClass.simpleName})")
            null
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= maxEdge) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxEdge) return source
        val scale = maxEdge.toFloat() / longest.toFloat()
        val targetW = maxOf(1, (source.width * scale).toInt())
        val targetH = maxOf(1, (source.height * scale).toInt())
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}
