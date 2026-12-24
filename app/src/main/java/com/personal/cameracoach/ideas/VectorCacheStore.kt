package com.personal.cameracoach.ideas

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Compact binary disk cache for precomputed float embedding vectors, keyed by a model
 * fingerprint so re-importing a different .litertlm model automatically invalidates stale vectors.
 */
class VectorCacheStore(private val cacheDir: File) {

    init {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }

    fun loadVectors(fileName: String, expectedFingerprint: String): Map<String, FloatArray> {
        val file = File(cacheDir, fileName)
        if (!file.exists()) return emptyMap()
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val magic = input.readInt()
                if (magic != CACHE_MAGIC) return emptyMap()
                val version = input.readInt()
                if (version != CACHE_VERSION) return emptyMap()
                val fingerprint = input.readUTF()
                if (fingerprint != expectedFingerprint) return emptyMap()

                val count = input.readInt()
                if (count < 0 || count > MAX_ENTRIES) return emptyMap()
                val result = LinkedHashMap<String, FloatArray>(count)
                for (i in 0 until count) {
                    val id = input.readUTF()
                    val dim = input.readInt()
                    if (dim <= 0 || dim > MAX_DIM) return emptyMap()
                    val vec = FloatArray(dim) { input.readFloat() }
                    result[id] = vec
                }
                result
            }
        }.getOrElse { emptyMap() }
    }

    fun saveVectors(fileName: String, modelFingerprint: String, vectors: Map<String, FloatArray>) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val target = File(cacheDir, fileName)
        val tmp = File(cacheDir, "$fileName.tmp")

        runCatching {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                out.writeInt(CACHE_MAGIC)
                out.writeInt(CACHE_VERSION)
                out.writeUTF(modelFingerprint)
                out.writeInt(vectors.size)
                vectors.forEach { (id, vec) ->
                    out.writeUTF(id)
                    out.writeInt(vec.size)
                    for (v in vec) {
                        out.writeFloat(v)
                    }
                }
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }.onFailure {
            tmp.delete()
        }
    }

    fun clearAll() {
        runCatching {
            File(cacheDir, RECIPE_CACHE_FILE).delete()
            File(cacheDir, STYLE_CACHE_FILE).delete()
        }
    }

    companion object {
        const val RECIPE_CACHE_FILE = "recipe_vectors_v1.bin"
        const val STYLE_CACHE_FILE = "style_vectors_v1.bin"

        private const val CACHE_MAGIC = 0x43435645 // "CCVE"
        private const val CACHE_VERSION = 1
        private const val MAX_ENTRIES = 500
        private const val MAX_DIM = 8192
    }
}
