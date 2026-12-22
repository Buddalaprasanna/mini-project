package com.smartattendance.ai

import com.smartattendance.ai.ml.EmbeddingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class EmbeddingMathTest {

    @Test
    fun l2NormalizeProducesUnitVector() {
        val raw = floatArrayOf(3f, 4f, 0f)
        val norm = EmbeddingMath.l2Normalize(raw)
        assertEquals(0.6f, norm[0], 1e-5f)
        assertEquals(0.8f, norm[1], 1e-5f)
        assertEquals(0.0f, norm[2], 1e-5f)
        val mag = sqrt(norm.sumOf { (it * it).toDouble() }).toFloat()
        assertEquals(1.0f, mag, 1e-5f)
    }

    @Test
    fun cosineSimilarityIdenticalAndOrthogonalVectors() {
        val a = floatArrayOf(1f, 2f, 3f)
        val b = floatArrayOf(2f, 4f, 6f)
        val c = floatArrayOf(-2f, 1f, 0f)

        assertEquals(1.0f, EmbeddingMath.cosineSimilarity(a, b), 1e-5f)
        assertEquals(0.0f, EmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-5f)
        assertTrue(EmbeddingMath.cosineSimilarity(a, c) < 0.2f)
    }

    @Test
    fun averageNormalizedEmbeddingsReturnsUnitCentroid() {
        val v1 = floatArrayOf(1f, 0f, 0f)
        val v2 = floatArrayOf(0f, 1f, 0f)
        val centroid = EmbeddingMath.averageNormalizedEmbeddings(listOf(v1, v2))
        val expected = (1.0 / sqrt(2.0)).toFloat()
        assertEquals(expected, centroid[0], 1e-5f)
        assertEquals(expected, centroid[1], 1e-5f)
        assertEquals(0f, centroid[2], 1e-5f)
    }
}
