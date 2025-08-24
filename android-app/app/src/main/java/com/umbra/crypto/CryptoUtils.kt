package com.umbra.crypto

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    data class Encrypted(val keyB64: String, val payloadB64: String)

    private const val AES = "AES"
    private const val AES_GCM_NO_PADDING = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_SIZE = 12

    fun generateKey(bits: Int = 256): SecretKey {
        return try {
            val kg = KeyGenerator.getInstance(AES)
            kg.init(bits)
            kg.generateKey()
        } catch (t: Throwable) {
            val kg = KeyGenerator.getInstance(AES)
            kg.init(128)
            kg.generateKey()
        }
    }

    fun encrypt(plainText: String): Encrypted {
        val key = generateKey()
        val iv = ByteArray(IV_SIZE)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val payload = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(cipherBytes, 0, payload, iv.size, cipherBytes.size)

        val keyB64 = Base64.encodeToString(key.encoded, Base64.NO_WRAP)
        val payloadB64 = Base64.encodeToString(payload, Base64.NO_WRAP)
        return Encrypted(keyB64, payloadB64)
    }

    fun decrypt(keyB64: String, payloadB64: String): String {
        val keyBytes = Base64.decode(keyB64, Base64.NO_WRAP)
        val payload = Base64.decode(payloadB64, Base64.NO_WRAP)
        if (payload.size <= IV_SIZE) return ""

        val iv = payload.copyOfRange(0, IV_SIZE)
        val cipherBytes = payload.copyOfRange(IV_SIZE, payload.size)

        val cipher = Cipher.getInstance(AES_GCM_NO_PADDING)
        val key = SecretKeySpec(keyBytes, AES)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }
}

