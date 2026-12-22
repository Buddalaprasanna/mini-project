package com.smartattendance.ai

import com.smartattendance.ai.security.FloatArrayCodec
import com.smartattendance.ai.security.PinHasher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatArrayCodecAndPinTest {

    @Test
    fun floatArrayRoundTripPreservesValues() {
        val vec = FloatArray(192) { idx -> (idx - 96) / 100f }
        val bytes = FloatArrayCodec.toBytes(vec)
        val decoded = FloatArrayCodec.fromBytes(bytes)
        assertArrayEquals(vec, decoded, 1e-6f)
    }

    @Test
    fun saltedPinHashVerifiesCorrectPinAndRejectsWrongPin() {
        val salt = PinHasher.generateSaltBase64()
        val hash = PinHasher.hashPin("2468", salt)

        assertTrue(PinHasher.verifyPin("2468", salt, hash))
        assertFalse(PinHasher.verifyPin("1357", salt, hash))
    }
}
