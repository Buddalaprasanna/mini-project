package com.smartattendance.ai

import com.smartattendance.ai.ml.FaceMatchResult
import com.smartattendance.ai.ml.MatchTier
import com.smartattendance.ai.ml.RegisteredStudentProfile
import com.smartattendance.ai.ml.TemporalConsistencyTracker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemporalConsistencyTrackerTest {

    private val alice = RegisteredStudentProfile(
        studentId = 1L,
        usn = "1MS22CS001",
        name = "Alice",
        department = "CSE",
        classSection = "5A",
        sampleEmbeddings = listOf(floatArrayOf(1f, 0f)),
        centroidEmbedding = floatArrayOf(1f, 0f)
    )

    private val bob = RegisteredStudentProfile(
        studentId = 2L,
        usn = "1MS22CS002",
        name = "Bob",
        department = "CSE",
        classSection = "5A",
        sampleEmbeddings = listOf(floatArrayOf(0f, 1f)),
        centroidEmbedding = floatArrayOf(0f, 1f)
    )

    private fun confirmed(student: RegisteredStudentProfile) = FaceMatchResult(
        tier = MatchTier.CONFIRMED,
        student = student,
        similarity = 0.85f,
        euclideanDistance = 0.54f,
        secondBestSimilarity = 0.2f,
        margin = 0.65f
    )

    @Test
    fun requiresConfiguredConsecutiveConfirmedFrames() {
        val tracker = TemporalConsistencyTracker(requiredConsistentFrames = 3, windowMs = 3000L)

        assertFalse(tracker.recordObservation(trackId = 7, matchResult = confirmed(alice), nowMs = 1000L))
        assertFalse(tracker.recordObservation(trackId = 7, matchResult = confirmed(alice), nowMs = 1400L))
        assertTrue(tracker.recordObservation(trackId = 7, matchResult = confirmed(alice), nowMs = 1800L))
    }

    @Test
    fun identitySwitchResetsStreak() {
        val tracker = TemporalConsistencyTracker(requiredConsistentFrames = 3, windowMs = 3000L)

        assertFalse(tracker.recordObservation(7, confirmed(alice), 1000L))
        assertFalse(tracker.recordObservation(7, confirmed(alice), 1400L))
        // Track flips to Bob -> resets streak to 1
        assertFalse(tracker.recordObservation(7, confirmed(bob), 1800L))
        assertFalse(tracker.recordObservation(7, confirmed(bob), 2200L))
        assertTrue(tracker.recordObservation(7, confirmed(bob), 2600L))
    }
}
