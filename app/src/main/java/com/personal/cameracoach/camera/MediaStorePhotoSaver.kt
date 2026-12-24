package com.personal.cameracoach.camera

import android.content.ContentResolver
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds [ImageCapture.OutputFileOptions] targeting the public gallery via MediaStore.
 */
object MediaStorePhotoSaver {
    private const val FOLDER_NAME = "CameraCoach"
    private const val FILE_PREFIX = "CC_"
    private const val MIME_TYPE_JPEG = "image/jpeg"

    fun createOutputOptions(
        contentResolver: ContentResolver,
        now: Date = Date()
    ): ImageCapture.OutputFileOptions {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(now)
        val displayName = "$FILE_PREFIX$timestamp"

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$displayName.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_JPEG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$FOLDER_NAME"
                )
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    FOLDER_NAME
                )
                if (!picturesDir.exists()) {
                    picturesDir.mkdirs()
                }
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, File(picturesDir, "$displayName.jpg").absolutePath)
            }
        }

        return ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        ).build()
    }
}
