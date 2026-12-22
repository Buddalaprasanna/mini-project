package com.smartattendance.ai.ml

/**
 * Enforces temporal consistency across consecutive live camera frames for each tracked face.
 * Prevents single-frame noise or transient false positives from automatically marking attendance.
 */
class TemporalConsistencyTracker(
    private val requiredConsistentFrames: Int = 3,
    private val windowMs: Long = 3500L,
    private val staleAfterMs: Long = 5000L
) {
    private data class CandidateTrack(
        var studentId: Long,
        var consecutiveCount: Int,
        var firstSeenMs: Long,
        var lastSeenMs: Long,
        var latestSimilarity: Float
    )

    // Keyed by ML Kit trackingId (or synthetic slot index if trackingId is null)
    private val tracks = mutableMapOf<Int, CandidateTrack>()

    /**
     * Records an observation for [trackId] and returns true only if the candidate
     * has reached [requiredConsistentFrames] consecutive CONFIRMED observations within [windowMs].
     */
    @Synchronized
    fun recordObservation(
        trackId: Int,
        matchResult: FaceMatchResult,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        pruneStale(nowMs)

        if (matchResult.tier != MatchTier.CONFIRMED || matchResult.student == null) {
            tracks.remove(trackId)
            return false
        }

        val studentId = matchResult.student.studentId
        val existing = tracks[trackId]
        if (existing == null || existing.studentId != studentId || (nowMs - existing.firstSeenMs) > windowMs) {
            tracks[trackId] = CandidateTrack(
                studentId = studentId,
                consecutiveCount = 1,
                firstSeenMs = nowMs,
                lastSeenMs = nowMs,
                latestSimilarity = matchResult.similarity
            )
            return requiredConsistentFrames <= 1
        }

        existing.consecutiveCount += 1
        existing.lastSeenMs = nowMs
        existing.latestSimilarity = matchResult.similarity
        return existing.consecutiveCount >= requiredConsistentFrames
    }

    @Synchronized
    fun currentStreak(trackId: Int): Int = tracks[trackId]?.consecutiveCount ?: 0

    @Synchronized
    fun clear() {
        tracks.clear()
    }

    private fun pruneStale(nowMs: Long) {
        val iterator = tracks.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.lastSeenMs > staleAfterMs) {
                iterator.remove()
            }
        }
    }
}
