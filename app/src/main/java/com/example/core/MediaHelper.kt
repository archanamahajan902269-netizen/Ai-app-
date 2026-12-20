package com.example.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.AttachmentPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object MediaHelper {

    suspend fun readImageAttachment(context: Context, uri: Uri): Result<AttachmentPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val name = queryDisplayName(context, uri) ?: "image.jpg"
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bitmap = decodeSampledBitmap(context, uri, maxDimension = 1280)
                    ?: error("Could not decode the selected image.")
                AttachmentPayload(
                    name = name,
                    mimeType = mime,
                    bitmap = bitmap
                )
            }
        }

    suspend fun readDocumentAttachment(context: Context, uri: Uri): Result<AttachmentPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val name = queryDisplayName(context, uri) ?: "document"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val data = input.readBytes()
                    require(data.size <= 15 * 1024 * 1024) {
                        "File is larger than 15 MB. Please choose a smaller document."
                    }
                    data
                } ?: error("Could not read selected file.")

                when {
                    mime == "application/pdf" -> AttachmentPayload(
                        name = name,
                        mimeType = mime,
                        pdfBytes = bytes
                    )
                    mime.startsWith("image/") -> {
                        val bitmap = decodeSampledBitmap(context, uri, maxDimension = 1280)
                            ?: error("Could not decode image file.")
                        AttachmentPayload(name = name, mimeType = mime, bitmap = bitmap)
                    }
                    else -> {
                        val text = bytes.toString(Charsets.UTF_8).take(12000)
                        AttachmentPayload(name = name, mimeType = mime, textContent = text)
                    }
                }
            }
        }

    private fun decodeSampledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, boundsOpts)
        }
        var sampleSize = 1
        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap, filenamePrefix: String = "ADIYAM_AI"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val filename = "${filenamePrefix}_${System.currentTimeMillis()}.png"
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ADIYAM AI")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: error("Failed to create gallery entry.")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("Failed to write image stream.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                "Saved to Pictures/ADIYAM AI/$filename"
            }
        }

    suspend fun shareBitmap(context: Context, bitmap: Bitmap, promptText: String) {
        val uri = withContext(Dispatchers.IO) {
            val cacheDir = File(context.cacheDir, "images").apply { mkdirs() }
            val imageFile = File(cacheDir, "adiyam_share_${System.currentTimeMillis()}.png")
            FileOutputStream(imageFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", imageFile)
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Created with ADIYAM AI: ${promptText.take(120)}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share AI Image"))
    }
}
