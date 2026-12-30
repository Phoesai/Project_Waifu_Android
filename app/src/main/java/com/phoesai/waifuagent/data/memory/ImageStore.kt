package com.phoesai.waifuagent.data.memory

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.phoesai.waifuagent.data.ai.EncodedImage
import com.phoesai.waifuagent.data.ai.ImageEncodeResult
import com.phoesai.waifuagent.data.ai.ImageEncoder
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Persists downsampled JPEG attachments in app-private `filesDir/attachments/`
 * so Photo Picker `content://` URIs surviving across app restarts are not required.
 * Never store secrets in `attachments/`.
 */
class ImageStore(context: Context) {
    private val attachmentsDir: File = File(context.applicationContext.filesDir, "attachments")

    private fun ensureAttachmentsDir(): File = attachmentsDir.apply {
        if (!exists()) mkdirs()
    }

    suspend fun persistEncoded(encoded: EncodedImage): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = Base64.decode(encoded.base64, Base64.NO_WRAP)
            val file = File(ensureAttachmentsDir(), "${UUID.randomUUID()}.jpg")
            file.writeBytes(bytes)
            Result.success(file.absolutePath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist encoded image attachment (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    suspend fun persistFromUri(resolver: ContentResolver, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            when (val encoded = ImageEncoder.encodeForGemini(resolver, uri)) {
                is ImageEncodeResult.Failure -> Result.failure(IllegalStateException(encoded.message))
                is ImageEncodeResult.Success -> persistEncoded(encoded.image)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist image attachment (${e.javaClass.simpleName})")
            Result.failure(e)
        }
    }

    suspend fun decodeThumbnail(localPath: String, maxSizePx: Int = 256): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(localPath)
            if (!file.exists() || !file.isFile) return@withContext null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localPath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxSizePx || bounds.outHeight / sampleSize > maxSizePx) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(localPath, opts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode attachment thumbnail (${e.javaClass.simpleName})")
            null
        }
    }

    suspend fun deleteFiles(paths: Collection<String>) = withContext(Dispatchers.IO) {
        for (path in paths) {
            try {
                val file = File(path)
                if (file.exists() && file.parentFile?.canonicalPath == attachmentsDir.canonicalPath) {
                    file.delete()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete attachment (${e.javaClass.simpleName})")
            }
        }
    }

    private companion object {
        const val TAG = "ImageStore"
    }
}
