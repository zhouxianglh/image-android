package com.zhouxianglh.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * Perceptual hashing for near-duplicate image detection.
 *
 * A fingerprint combines:
 *  - a 64-bit dHash (difference hash) from a 9x8 grayscale downscale, which captures
 *    structure, and
 *  - a 4x4 grid of average colours, which stops structurally similar but differently
 *    coloured pictures (screenshots, solid backgrounds) from being grouped.
 *
 * Two pictures are similar when the dHash Hamming distance is within [DEFAULT_THRESHOLD]
 * **and** the average colour difference is within [COLOR_TOLERANCE].
 */
class PerceptualHasher(private val context: Context) {

    private val cache = LruCache<String, Fingerprint>(4096)

    suspend fun fingerprint(item: KeyedImage): Fingerprint? = withContext(Dispatchers.IO) {
        cache.get(item.cacheKey)?.let { return@withContext it }
        val bitmap = decodeScaled(item.uri, 64) ?: return@withContext null
        val value = try {
            Fingerprint(dHash(bitmap), colorGrid(bitmap))
        } catch (_: Throwable) {
            null
        } finally {
            bitmap.recycle()
        }
        if (value != null) cache.put(item.cacheKey, value)
        value
    }

    /** Decodes a small bitmap; ImageDecoder also normalises EXIF rotation. */
    private fun decodeScaled(uri: Uri, target: Int): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxDim = max(info.size.width, info.size.height)
                var sample = 1
                while (maxDim / (sample * 2) >= target) sample *= 2
                decoder.setTargetSampleSize(sample)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
        }.getOrNull()
    }

    /** 9x8 grayscale difference hash packed into a Long. */
    private fun dHash(source: Bitmap): Long {
        val w = 9
        val h = 8
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== source) small.recycle()

        val gray = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            gray[i] = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }

        var hash = 0L
        var bit = 0
        for (y in 0 until h) {
            for (x in 0 until w - 1) {
                if (gray[y * w + x] > gray[y * w + x + 1]) hash = hash or (1L shl bit)
                bit++
            }
        }
        return hash
    }

    /** Average colour of each cell of a 4x4 grid, stored as R,G,B triples. */
    private fun colorGrid(source: Bitmap): IntArray {
        val grid = 4
        val small = Bitmap.createScaledBitmap(source, grid * 4, grid * 4, true)
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== source) small.recycle()

        val sums = IntArray(grid * grid * 3)
        val counts = IntArray(grid * grid)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val cell = (y * grid / h) * grid + (x * grid / w)
                val p = pixels[y * w + x]
                sums[cell * 3] += (p shr 16) and 0xFF
                sums[cell * 3 + 1] += (p shr 8) and 0xFF
                sums[cell * 3 + 2] += p and 0xFF
                counts[cell]++
            }
        }
        val out = IntArray(grid * grid * 3)
        for (cell in counts.indices) {
            val n = max(counts[cell], 1)
            out[cell * 3] = sums[cell * 3] / n
            out[cell * 3 + 1] = sums[cell * 3 + 1] / n
            out[cell * 3 + 2] = sums[cell * 3 + 2] / n
        }
        return out
    }

    companion object {
        /** dHash Hamming distance treated as "same picture". */
        const val DEFAULT_THRESHOLD = 5

        /** Maximum average per-channel colour difference still considered the same picture. */
        const val COLOR_TOLERANCE = 24.0

        fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

        fun colorDistance(a: IntArray, b: IntArray): Double {
            if (a.size != b.size || a.isEmpty()) return Double.MAX_VALUE
            var sum = 0L
            for (i in a.indices) sum += abs(a[i] - b[i])
            return sum.toDouble() / a.size
        }

        fun similar(a: Fingerprint, b: Fingerprint, threshold: Int): Boolean {
            if (hamming(a.structure, b.structure) > threshold) return false
            return colorDistance(a.colors, b.colors) <= COLOR_TOLERANCE
        }

        /**
         * Groups images into similarity clusters.
         * Items without a fingerprint (unreadable) are skipped.
         */
        fun group(
            items: List<KeyedImage>,
            fingerprints: Map<String, Fingerprint>,
            threshold: Int = DEFAULT_THRESHOLD,
        ): List<List<KeyedImage>> {
            val valid = items.filter { fingerprints.containsKey(it.cacheKey) }
            if (valid.isEmpty()) return emptyList()

            val n = valid.size
            val parent = IntArray(n) { it }

            fun find(i: Int): Int {
                var x = i
                while (parent[x] != x) {
                    parent[x] = parent[parent[x]]
                    x = parent[x]
                }
                return x
            }

            fun union(a: Int, b: Int) {
                val ra = find(a)
                val rb = find(b)
                if (ra != rb) parent[max(ra, rb)] = minOf(ra, rb)
            }

            // Multi-index hashing: split the 64-bit hash into 8 bands of 8 bits.
            // Two hashes within `threshold` <= 7 differing bits must share at least one
            // identical band (pigeonhole), so candidate pairs are found exactly.
            val bands = 8
            val bandBits = 64 / bands
            val bandMask = (1L shl bandBits) - 1L
            val index = HashMap<Long, MutableList<Int>>()
            for (i in 0 until n) {
                val h = fingerprints.getValue(valid[i].cacheKey).structure
                for (b in 0 until bands) {
                    val band = (h ushr (b * bandBits)) and bandMask
                    val key = (b.toLong() shl 32) or band
                    index.getOrPut(key) { ArrayList() }.add(i)
                }
            }

            for (bucket in index.values) {
                if (bucket.size < 2) continue
                for (i in bucket.indices) {
                    for (j in i + 1 until bucket.size) {
                        val a = bucket[i]
                        val b = bucket[j]
                        if (find(a) == find(b)) continue
                        val fa = fingerprints.getValue(valid[a].cacheKey)
                        val fb = fingerprints.getValue(valid[b].cacheKey)
                        if (similar(fa, fb, threshold)) union(a, b)
                    }
                }
            }

            val clusters = HashMap<Int, MutableList<KeyedImage>>()
            for (i in 0 until n) {
                clusters.getOrPut(find(i)) { ArrayList() }.add(valid[i])
            }
            return clusters.values.filter { it.size > 1 }
        }
    }
}

/** Structural hash plus a coarse colour signature. */
data class Fingerprint(
    val structure: Long,
    val colors: IntArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Fingerprint) return false
        return structure == other.structure && colors.contentEquals(other.colors)
    }

    override fun hashCode(): Int = 31 * structure.hashCode() + colors.contentHashCode()
}

/** Minimal view of a media row that the hasher needs. */
data class KeyedImage(
    val id: Long,
    val uri: Uri,
    val cacheKey: String,
)
