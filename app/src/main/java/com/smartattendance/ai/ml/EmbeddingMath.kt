package com.smartattendance.ai.ml

import kotlin.math.sqrt

object EmbeddingMath {

    fun l2Normalize(vector: FloatArray): FloatArray {
        if (vector.isEmpty()) return vector
        var sumSq = 0.0
        for (v in vector) {
            sumSq += v.toDouble() * v.toDouble()
        }
        val norm = sqrt(sumSq)
        if (norm <= 1e-12) return vector.copyOf()
        val inv = (1.0 / norm).toFloat()
        return FloatArray(vector.size) { idx -> vector[idx] * inv }
    }

    /**
     * Computes cosine similarity in [-1, 1] between two embeddings.
     * Inputs are normalized defensively if needed so comparisons remain invariant to scale.
     */
    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size && a.isNotEmpty()) {
            "Embedding dimension mismatch: ${a.size} vs ${b.size}"
        }
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-12) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun euclideanDistance(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size && a.isNotEmpty()) {
            "Embedding dimension mismatch: ${a.size} vs ${b.size}"
        }
        var sumSq = 0.0
        for (i in a.indices) {
            val diff = a[i].toDouble() - b[i].toDouble()
            sumSq += diff * diff
        }
        return sqrt(sumSq).toFloat()
    }

    fun averageNormalizedEmbeddings(embeddings: List<FloatArray>): FloatArray {
        require(embeddings.isNotEmpty()) { "Cannot average empty embedding list" }
        val dim = embeddings.first().size
        val sum = DoubleArray(dim)
        for (vec in embeddings) {
            require(vec.size == dim) { "Embedding dimension mismatch in centroid calculation" }
            val norm = l2Normalize(vec)
            for (i in 0 until dim) {
                sum[i] += norm[i].toDouble()
            }
        }
        val mean = FloatArray(dim) { i -> (sum[i] / embeddings.size).toFloat() }
        return l2Normalize(mean)
    }
}
