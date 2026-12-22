package com.smartattendance.ai

import com.smartattendance.ai.ml.EmbeddingMath
import com.smartattendance.ai.ml.FaceMatcher
import com.smartattendance.ai.ml.MatchThresholdConfig
import com.smartattendance.ai.ml.MatchTier
import com.smartattendance.ai.ml.RegisteredStudentProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FaceMatcherTest {

    private val matcher = FaceMatcher()
    private val config = MatchThresholdConfig(
        confirmedThreshold = 0.72f,
        uncertainThreshold = 0.56f,
        minMargin = 0.05f
    )

    private fun makeProfile(id: Long, usn: String, name: String, vec: FloatArray): RegisteredStudentProfile {
        val norm = EmbeddingMath.l2Normalize(vec)
        return RegisteredStudentProfile(
            studentId = id,
            usn = usn,
            name = name,
            department = "CSE",
            classSection = "5A",
            sampleEmbeddings = listOf(norm),
            centroidEmbedding = norm
        )
    }

    @Test
    fun confirmedMatchIdentifiesRegisteredStudent() {
        val alice = makeProfile(1L, "1MS22CS001", "Alice", floatArrayOf(1f, 0f, 0f, 0f))
        val bob = makeProfile(2L, "1MS22CS002", "Bob", floatArrayOf(0f, 1f, 0f, 0f))

        val query = floatArrayOf(0.98f, 0.1f, 0.05f, 0f)
        val result = matcher.match(query, listOf(alice, bob), config)

        assertEquals(MatchTier.CONFIRMED, result.tier)
        assertEquals("Alice", result.student?.name)
        assertEquals("1MS22CS001", result.student?.usn)
    }

    @Test
    fun ambiguousMarginDowngradesToUncertain() {
        // Two similar profiles with small separation so margin < 0.05
        val twinA = makeProfile(1L, "1MS22CS010", "Twin A", floatArrayOf(0.85f, 0.52f, 0f, 0f))
        val twinB = makeProfile(2L, "1MS22CS011", "Twin B", floatArrayOf(0.82f, 0.57f, 0f, 0f))

        val query = floatArrayOf(0.84f, 0.54f, 0f, 0f)
        val result = matcher.match(query, listOf(twinA, twinB), config)

        assertEquals(MatchTier.UNCERTAIN, result.tier)
    }

    @Test
    fun unrelatedEmbeddingReturnsUnknownPerson() {
        val alice = makeProfile(1L, "1MS22CS001", "Alice", floatArrayOf(1f, 0f, 0f, 0f))
        val impostor = floatArrayOf(0f, 0f, 1f, 0f)

        val result = matcher.match(impostor, listOf(alice), config)

        assertEquals(MatchTier.UNKNOWN, result.tier)
        assertNull(result.student)
    }
}
