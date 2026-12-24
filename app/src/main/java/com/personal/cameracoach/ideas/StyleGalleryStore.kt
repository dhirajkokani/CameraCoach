package com.personal.cameracoach.ideas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.media.ExifInterface
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class StylePhoto(
    val id: String,
    val filePath: String,
    val addedAtMs: Long
)

/**
 * Stores private resized thumbnails (max 512px) of the user's "My Style" reference photos
 * inside app-private storage so they survive app restarts and require no external URI permissions.
 */
class StyleGalleryStore(private val context: Context) {

    private val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    private val indexFile = File(dir, INDEX_FILE_NAME)

    fun listPhotos(): List<StylePhoto> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val path = obj.getString("path")
                    val addedAt = obj.optLong("addedAt", 0L)
                    if (File(path).exists()) {
                        add(StylePhoto(id = id, filePath = path, addedAtMs = addedAt))
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    fun importPhotos(
        uris: List<Uri>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): List<StylePhoto> {
        if (!dir.exists()) dir.mkdirs()
        val current = listPhotos().toMutableList()
        val remaining = (MAX_PHOTOS - current.size).coerceAtLeast(0)
        val toImport = uris.take(remaining)

        toImport.forEachIndexed { idx, uri ->
            runCatching {
                val bitmap = decodeResizedOrientedBitmap(uri, THUMB_MAX_DIM_PX) ?: return@runCatching
                try {
                    val id = UUID.randomUUID().toString()
                    val outFile = File(dir, "$id.jpg")
                    FileOutputStream(outFile).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
                    }
                    current.add(
                        StylePhoto(
                            id = id,
                            filePath = outFile.absolutePath,
                            addedAtMs = System.currentTimeMillis()
                        )
                    )
                } finally {
                    bitmap.recycle()
                }
            }
            onProgress(idx + 1, toImport.size)
        }

        saveIndex(current)
        return current
    }

    fun removePhoto(id: String): List<StylePhoto> {
        val current = listPhotos().toMutableList()
        val removed = current.filter { it.id == id }
        removed.forEach { runCatching { File(it.filePath).delete() } }
        current.removeAll { it.id == id }
        saveIndex(current)
        return current
    }

    fun clearAll() {
        listPhotos().forEach { runCatching { File(it.filePath).delete() } }
        runCatching { indexFile.delete() }
    }

    fun loadBitmap(photo: StylePhoto): Bitmap? =
        runCatching { BitmapFactory.decodeFile(photo.filePath) }.getOrNull()

    private fun saveIndex(photos: List<StylePhoto>) {
        val array = JSONArray()
        photos.forEach { photo ->
            array.put(
                JSONObject().apply {
                    put("id", photo.id)
                    put("path", photo.filePath)
                    put("addedAt", photo.addedAtMs)
                }
            )
        }
        runCatching { indexFile.writeText(array.toString()) }
    }

    private fun decodeResizedOrientedBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 ||
            bounds.outHeight / sampleSize > maxDim * 2
        ) {
            sampleSize *= 2
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(
                stream,
                null,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            )
        } ?: return null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            }
        }

        val oriented = if (matrix.isIdentity) {
            decoded
        } else {
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            rotated
        }

        val longest = max(oriented.width, oriented.height)
        if (longest <= maxDim) return oriented

        val scale = maxDim.toFloat() / longest.toFloat()
        val targetW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
        if (scaled !== oriented) oriented.recycle()
        return scaled
    }

    companion object {
        const val MIN_RECOMMENDED_PHOTOS = 5
        const val MAX_PHOTOS = 50
        const val THUMB_MAX_DIM_PX = 512
        private const val JPEG_QUALITY = 85
        private const val DIR_NAME = "my_style"
        private const val INDEX_FILE_NAME = "index.json"
    }
}
