package com.personal.cameracoach.ideas

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File

enum class IdeasSourceMode {
    RECIPES,
    MY_STYLE
}

sealed interface IdeasResult {
    data class Recipes(
        val matches: List<RankedMatch<ShotRecipe>>,
        val usedCacheOnly: Boolean
    ) : IdeasResult

    data class StyleGuides(
        val matches: List<RankedMatch<StylePhoto>>,
        val usedCacheOnly: Boolean
    ) : IdeasResult
}

/**
 * Coordinates offline "Coach Me" runs:
 * - Caches recipe and "My Style" vectors on disk keyed by model fingerprint.
 * - On repeat taps, loads vectors from disk and embeds ONLY the single resized live frame (max 512px).
 * - Loads UniversalEmbedder on demand and immediately releases it after each run.
 */
class ShotIdeasCoordinator(context: Context) {

    val modelManager = EmbeddingModelManager(context.applicationContext)
    val styleStore = StyleGalleryStore(context.applicationContext)
    private val cacheStore = VectorCacheStore(File(context.applicationContext.filesDir, "embedding_cache"))

    fun currentModelInfo(): ImportedModelInfo? = modelManager.getImportedModel()

    fun listStylePhotos(): List<StylePhoto> = styleStore.listPhotos()

    fun importModel(
        uri: Uri,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit
    ): Result<ImportedModelInfo> {
        val result = modelManager.importFromUri(uri, onProgress)
        if (result.isSuccess) {
            cacheStore.clearAll()
        }
        return result
    }

    fun importStylePhotos(
        uris: List<Uri>,
        onProgress: (done: Int, total: Int) -> Unit
    ): List<StylePhoto> = styleStore.importPhotos(uris, onProgress)

    fun removeStylePhoto(id: String): List<StylePhoto> {
        val updated = styleStore.removePhoto(id)
        val model = modelManager.getImportedModel()
        if (model != null) {
            val cached = cacheStore.loadVectors(VectorCacheStore.STYLE_CACHE_FILE, model.fingerprint)
                .filterKeys { it != id }
            cacheStore.saveVectors(VectorCacheStore.STYLE_CACHE_FILE, model.fingerprint, cached)
        }
        return updated
    }

    fun clearStylePhotos() {
        styleStore.clearAll()
        val model = modelManager.getImportedModel()
        if (model != null) {
            cacheStore.saveVectors(VectorCacheStore.STYLE_CACHE_FILE, model.fingerprint, emptyMap())
        }
    }

    fun analyzeFrame(
        frame512: Bitmap,
        sourceMode: IdeasSourceMode,
        onStatus: (String) -> Unit
    ): Result<IdeasResult> {
        val modelInfo = modelManager.getImportedModel()
            ?: return Result.failure(IllegalStateException("Import the EmbeddingGemma 2 .litertlm file first."))

        if (sourceMode == IdeasSourceMode.MY_STYLE) {
            val photos = styleStore.listPhotos()
            if (photos.size < StyleGalleryStore.MIN_RECOMMENDED_PHOTOS) {
                return Result.failure(
                    IllegalStateException(
                        "Add at least ${StyleGalleryStore.MIN_RECOMMENDED_PHOTOS} reference photos for My Style (${photos.size}/${StyleGalleryStore.MIN_RECOMMENDED_PHOTOS} saved)."
                    )
                )
            }
        }

        onStatus("Loading EmbeddingGemma 2 on CPU…")

        return modelManager.withEmbedder { embedder ->
            onStatus("Analyzing current frame…")
            val queryVector = modelManager.embedImageVector(embedder, frame512)

            when (sourceMode) {
                IdeasSourceMode.RECIPES -> {
                    val cached = cacheStore.loadVectors(
                        VectorCacheStore.RECIPE_CACHE_FILE,
                        modelInfo.fingerprint
                    ).toMutableMap()

                    val missing = ShotRecipeCatalog.recipes.filter { !cached.containsKey(it.id) }
                    val usedCacheOnly = missing.isEmpty()

                    if (missing.isNotEmpty()) {
                        missing.forEachIndexed { idx, recipe ->
                            onStatus("Caching shot recipes (${idx + 1}/${missing.size})…")
                            cached[recipe.id] = modelManager.embedTextVector(embedder, recipe.embeddingText)
                        }
                        cacheStore.saveVectors(
                            VectorCacheStore.RECIPE_CACHE_FILE,
                            modelInfo.fingerprint,
                            cached
                        )
                    }

                    val candidates = ShotRecipeCatalog.recipes.mapNotNull { recipe ->
                        cached[recipe.id]?.let { recipe to it }
                    }
                    IdeasResult.Recipes(
                        matches = EmbeddingMath.topK(queryVector, candidates, k = 3),
                        usedCacheOnly = usedCacheOnly
                    )
                }

                IdeasSourceMode.MY_STYLE -> {
                    val photos = styleStore.listPhotos()
                    val cached = cacheStore.loadVectors(
                        VectorCacheStore.STYLE_CACHE_FILE,
                        modelInfo.fingerprint
                    ).toMutableMap()

                    val validIds = photos.map { it.id }.toSet()
                    cached.keys.retainAll(validIds)

                    val missing = photos.filter { !cached.containsKey(it.id) }
                    val usedCacheOnly = missing.isEmpty()

                    if (missing.isNotEmpty()) {
                        missing.forEachIndexed { idx, photo ->
                            onStatus("Indexing My Style photos (${idx + 1}/${missing.size})…")
                            val thumb = styleStore.loadBitmap(photo)
                            if (thumb != null) {
                                try {
                                    cached[photo.id] = modelManager.embedImageVector(embedder, thumb)
                                } finally {
                                    thumb.recycle()
                                }
                            }
                        }
                        cacheStore.saveVectors(
                            VectorCacheStore.STYLE_CACHE_FILE,
                            modelInfo.fingerprint,
                            cached
                        )
                    }

                    val candidates = photos.mapNotNull { photo ->
                        cached[photo.id]?.let { photo to it }
                    }
                    IdeasResult.StyleGuides(
                        matches = EmbeddingMath.topK(queryVector, candidates, k = 3),
                        usedCacheOnly = usedCacheOnly
                    )
                }
            }
        }
    }
}
