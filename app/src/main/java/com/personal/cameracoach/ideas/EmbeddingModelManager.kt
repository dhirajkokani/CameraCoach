package com.personal.cameracoach.ideas

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedder
import com.google.mediapipe.tasks.retrieval.universalembedder.UniversalEmbedderOptions
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class ImportedModelInfo(
    val fileName: String,
    val sizeBytes: Long,
    val fingerprint: String,
    val filePath: String
)

/**
 * Manages the user-imported EmbeddingGemma 2 Text-Vision 440M `.litertlm` model file in
 * app-private storage and loads MediaPipe [UniversalEmbedder] (CPU delegate) strictly on demand,
 * releasing native resources immediately after each use.
 */
class EmbeddingModelManager(private val context: Context) {

    private val modelDir = File(context.filesDir, MODEL_DIR_NAME).apply { mkdirs() }
    private val modelFile = File(modelDir, MODEL_FILE_NAME)
    private val metaFile = File(modelDir, META_FILE_NAME)

    fun getImportedModel(): ImportedModelInfo? {
        if (!modelFile.exists() || modelFile.length() <= 0L) return null
        val size = modelFile.length()
        val displayName = runCatching {
            if (metaFile.exists()) {
                JSONObject(metaFile.readText()).optString("fileName", MODEL_FILE_NAME)
            } else {
                MODEL_FILE_NAME
            }
        }.getOrDefault(MODEL_FILE_NAME)

        val fingerprint = "${displayName}_${size}_${modelFile.lastModified()}"
        return ImportedModelInfo(
            fileName = displayName,
            sizeBytes = size,
            fingerprint = fingerprint,
            filePath = modelFile.absolutePath
        )
    }

    fun importFromUri(
        uri: Uri,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<ImportedModelInfo> = runCatching {
        if (!modelDir.exists()) modelDir.mkdirs()

        var displayName = MODEL_FILE_NAME
        var totalBytes = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    totalBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val tmpFile = File(modelDir, "$MODEL_FILE_NAME.tmp")
        var copied = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tmpFile).use { output ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    copied += read
                    onProgress(copied, totalBytes)
                }
                output.fd.sync()
            }
        } ?: error("Could not open selected model file.")

        if (copied <= 0L) {
            tmpFile.delete()
            error("Selected file was empty.")
        }

        if (modelFile.exists()) modelFile.delete()
        check(tmpFile.renameTo(modelFile)) { "Could not save model into app storage." }

        val metaJson = JSONObject().apply {
            put("fileName", displayName)
            put("sizeBytes", copied)
        }
        metaFile.writeText(metaJson.toString())

        getImportedModel() ?: error("Model metadata could not be read.")
    }

    fun deleteModel() {
        runCatching { modelFile.delete() }
        runCatching { metaFile.delete() }
    }

    /**
     * Loads [UniversalEmbedder] on CPU only for the duration of [block], then immediately closes it.
     */
    fun <T> withEmbedder(block: (UniversalEmbedder) -> T): Result<T> {
        val info = getImportedModel()
            ?: return Result.failure(IllegalStateException("No .litertlm model imported yet."))

        val file = File(info.filePath)
        var embedder: UniversalEmbedder? = null
        return try {
            embedder = createEmbedderFromDisk(file)
            Result.success(block(embedder))
        } catch (oom: OutOfMemoryError) {
            Result.failure(
                RuntimeException(
                    "Not enough memory to run EmbeddingGemma 2 right now. Close background apps and try again. Live Coach is still active.",
                    oom
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { embedder?.close() }
        }
    }

    private fun createEmbedderFromDisk(file: File): UniversalEmbedder {
        val cacheDirPath = File(context.cacheDir, "litertlm_cache").apply { mkdirs() }.absolutePath

        // Primary path per MediaPipe docs: ParcelFileDescriptor.detachFd() -> setModelAssetFileDescriptor.
        val fdAttempt = runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val fd = pfd.detachFd()
            val options = UniversalEmbedderOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetFileDescriptor(fd)
                        .setDelegate(Delegate.CPU)
                        .build()
                )
                .setTextDelegate(Delegate.CPU)
                .setVisionDelegate(Delegate.CPU)
                .setL2Normalize(true)
                .setVisionTokensPerImage(70)
                .setCacheDir(cacheDirPath)
                .build()
            UniversalEmbedder.createFromOptions(context.applicationContext, options)
        }

        if (fdAttempt.isSuccess) return fdAttempt.getOrThrow()

        // Secondary fallback: direct filesystem path in setModelAssetPath (supported by UniversalEmbedder bytecode).
        val pathOptions = UniversalEmbedderOptions.builder()
            .setBaseOptions(
                BaseOptions.builder()
                    .setModelAssetPath(file.absolutePath)
                    .setDelegate(Delegate.CPU)
                    .build()
            )
            .setTextDelegate(Delegate.CPU)
            .setVisionDelegate(Delegate.CPU)
            .setL2Normalize(true)
            .setVisionTokensPerImage(70)
            .setCacheDir(cacheDirPath)
            .build()

        return try {
            UniversalEmbedder.createFromOptions(context.applicationContext, pathOptions)
        } catch (pathError: Throwable) {
            val fdError = fdAttempt.exceptionOrNull()
            throw RuntimeException(
                "Could not load .litertlm model on disk (FD error: ${fdError?.javaClass?.simpleName}: ${fdError?.localizedMessage}; path error: ${pathError.javaClass.simpleName}: ${pathError.localizedMessage})",
                pathError
            )
        }
    }

    fun embedTextVector(embedder: UniversalEmbedder, text: String): FloatArray {
        val result = embedder.embedText(text)
        val raw = result.embeddings().firstOrNull()?.floatEmbedding()
            ?: error("Model returned empty text embedding.")
        return EmbeddingMath.l2Normalize(raw)
    }

    /**
     * Copies [bitmap] before wrapping in [MPImage] so MPImage.close() never recycles a caller-owned Bitmap.
     */
    fun embedImageVector(embedder: UniversalEmbedder, bitmap: Bitmap): FloatArray {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val mpImage = BitmapImageBuilder(copy).build()
        return try {
            val result = embedder.embedImage(mpImage)
            val raw = result.embeddings().firstOrNull()?.floatEmbedding()
                ?: error("Model returned empty image embedding.")
            EmbeddingMath.l2Normalize(raw)
        } finally {
            mpImage.close()
            if (!copy.isRecycled) copy.recycle()
        }
    }

    companion object {
        private const val MODEL_DIR_NAME = "models"
        private const val MODEL_FILE_NAME = "embeddinggemma-2-text-vision-440m.litertlm"
        private const val META_FILE_NAME = "model_meta.json"
        private const val COPY_BUFFER_BYTES = 256 * 1024
        const val HF_MODEL_REPO = "litert-community/embeddinggemma-2-text-vision-440m-litert-lm"
    }
}
