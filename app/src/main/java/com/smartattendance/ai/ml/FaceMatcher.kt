package com.smartattendance.ai.ml

enum class MatchTier {
    CONFIRMED,
    UNCERTAIN,
    UNKNOWN
}

data class RegisteredStudentProfile(
    val studentId: Long,
    val usn: String,
    val name: String,
    val department: String,
    val classSection: String,
    val sampleEmbeddings: List<FloatArray>,
    val centroidEmbedding: FloatArray
)

data class FaceMatchResult(
    val tier: MatchTier,
    val student: RegisteredStudentProfile?,
    val similarity: Float,
    val euclideanDistance: Float,
    val secondBestSimilarity: Float,
    val margin: Float
)

data class MatchThresholdConfig(
    val confirmedThreshold: Float,
    val uncertainThreshold: Float,
    val minMargin: Float
)

class FaceMatcher {

    /**
     * Compares a query embedding against all registered student profiles.
     * Uses both each student's centroid embedding and individual registration sample embeddings
     * (taking a weighted blend: 0.45 * centroid + 0.55 * bestSample) so single-pose variations don't
     * unfairly penalize valid matches while preserving discriminative margin against impostors.
     */
    fun match(
        queryEmbedding: FloatArray,
        profiles: List<RegisteredStudentProfile>,
        config: MatchThresholdConfig
    ): FaceMatchResult {
        if (profiles.isEmpty()) {
            return FaceMatchResult(
                tier = MatchTier.UNKNOWN,
                student = null,
                similarity = 0f,
                euclideanDistance = 2f,
                secondBestSimilarity = 0f,
                margin = 0f
            )
        }

        val normalizedQuery = EmbeddingMath.l2Normalize(queryEmbedding)

        var bestProfile: RegisteredStudentProfile? = null
        var bestScore = -1f
        var bestDistance = 2f
        var secondBestScore = -1f

        for (profile in profiles) {
            if (profile.sampleEmbeddings.isEmpty()) continue
            val centroidScore = EmbeddingMath.cosineSimilarity(normalizedQuery, profile.centroidEmbedding)
            var bestSampleScore = -1f
            for (sample in profile.sampleEmbeddings) {
                val s = EmbeddingMath.cosineSimilarity(normalizedQuery, sample)
                if (s > bestSampleScore) bestSampleScore = s
            }
            val blendedScore = (0.45f * centroidScore + 0.55f * bestSampleScore).coerceIn(-1f, 1f)
            if (blendedScore > bestScore) {
                secondBestScore = bestScore
                bestScore = blendedScore
                bestProfile = profile
                bestDistance = EmbeddingMath.euclideanDistance(normalizedQuery, profile.centroidEmbedding)
            } else if (blendedScore > secondBestScore) {
                secondBestScore = blendedScore
            }
        }

        val effectiveSecond = if (secondBestScore < -0.5f) 0f else secondBestScore
        val margin = if (profiles.size > 1) bestScore - effectiveSecond else bestScore

        val tier = when {
            bestProfile == null -> MatchTier.UNKNOWN
            bestScore >= config.confirmedThreshold && (profiles.size == 1 || margin >= config.minMargin) ->
                MatchTier.CONFIRMED
            bestScore >= config.uncertainThreshold ->
                MatchTier.UNCERTAIN
            else -> MatchTier.UNKNOWN
        }

        return FaceMatchResult(
            tier = tier,
            student = if (tier == MatchTier.UNKNOWN) null else bestProfile,
            similarity = bestScore.coerceAtLeast(0f),
            euclideanDistance = bestDistance,
            secondBestSimilarity = effectiveSecond.coerceAtLeast(0f),
            margin = margin
        )
    }
}
