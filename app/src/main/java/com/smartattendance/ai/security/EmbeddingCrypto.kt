package com.smartattendance.ai.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface EmbeddingCipher {
    fun encrypt(embedding: FloatArray): ByteArray
    fun decrypt(payload: ByteArray): FloatArray
}

object FloatArrayCodec {
    fun toBytes(values: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach { buffer.putFloat(it) }
        return buffer.array()
    }

    fun fromBytes(bytes: ByteArray): FloatArray {
        require(bytes.size % 4 == 0) { "Invalid float byte length: ${bytes.size}" }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 4) { buffer.float }
    }
}

/**
 * Encrypts facial embeddings at rest using an Android Keystore AES-256-GCM key.
 * Payload layout: [1-byte version=1][12-byte GCM IV][ciphertext + 128-bit GCM auth tag].
 */
class KeystoreEmbeddingCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : EmbeddingCipher {

    override fun encrypt(embedding: FloatArray): ByteArray {
        val rawBytes = FloatArrayCodec.toBytes(embedding)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(rawBytes)
        return ByteArray(1 + iv.size + encrypted.size).apply {
            this[0] = FORMAT_VERSION
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
        }
    }

    override fun decrypt(payload: ByteArray): FloatArray {
        require(payload.size > 1 + IV_LENGTH_BYTES) { "Corrupted encrypted embedding payload" }
        require(payload[0] == FORMAT_VERSION) { "Unsupported embedding payload version: ${payload[0]}" }
        val iv = payload.copyOfRange(1, 1 + IV_LENGTH_BYTES)
        val ciphertext = payload.copyOfRange(1 + IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val rawBytes = cipher.doFinal(ciphertext)
        return FloatArrayCodec.fromBytes(rawBytes)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "smart_attendance_embedding_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT_VERSION: Byte = 1
        private const val IV_LENGTH_BYTES = 12
        private const val TAG_LENGTH_BITS = 128
    }
}
