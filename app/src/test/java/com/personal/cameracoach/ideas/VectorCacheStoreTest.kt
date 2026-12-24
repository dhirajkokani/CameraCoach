package com.personal.cameracoach.ideas

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VectorCacheStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun roundTripsVectorsWhenFingerprintMatches() {
        val store = VectorCacheStore(tempFolder.newFolder("cache"))
        val vectors = mapOf(
            "p01" to floatArrayOf(0.1f, 0.2f, -0.3f),
            "fd01" to floatArrayOf(0.9f, -0.5f, 0.4f)
        )
        store.saveVectors(VectorCacheStore.RECIPE_CACHE_FILE, "fp_v1", vectors)

        val loaded = store.loadVectors(VectorCacheStore.RECIPE_CACHE_FILE, "fp_v1")
        assertEquals(2, loaded.size)
        assertArrayEquals(vectors["p01"], loaded["p01"], 1e-6f)
        assertArrayEquals(vectors["fd01"], loaded["fd01"], 1e-6f)
    }

    @Test
    fun invalidatesCacheWhenModelFingerprintChanges() {
        val store = VectorCacheStore(tempFolder.newFolder("cache2"))
        store.saveVectors(
            VectorCacheStore.STYLE_CACHE_FILE,
            "model_old",
            mapOf("photo1" to floatArrayOf(1f, 0f))
        )
        val loaded = store.loadVectors(VectorCacheStore.STYLE_CACHE_FILE, "model_new")
        assertTrue(loaded.isEmpty())
    }
}
