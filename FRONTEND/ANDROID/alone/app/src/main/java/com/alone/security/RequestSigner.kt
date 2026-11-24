package com.alone.security

import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class SignedHeaders(
    val timestamp: Long,
    val nonce: String,
    val signature: String
)

/**
 * Enterprise cryptographic request signer.
 * Enforces zero-trust command integrity and anti-replay defense.
 */
object RequestSigner {
    private const val HMAC_SHA256 = "HmacSHA256"

    private fun encodeBase64(bytes: ByteArray): String {
        return Base64.getEncoder().encodeToString(bytes)
    }

    /**
     * Signs payload using HMAC-SHA256 with timestamp and unique nonce.
     */
    fun sign(payload: String, secretKey: String): SignedHeaders {
        val timestamp = System.currentTimeMillis()
        val nonce = UUID.randomUUID().toString()
        val canonicalString = "$timestamp:$nonce:$payload"

        val mac = Mac.getInstance(HMAC_SHA256)
        val secretKeySpec = SecretKeySpec(secretKey.toByteArray(Charsets.UTF_8), HMAC_SHA256)
        mac.init(secretKeySpec)
        val hmacBytes = mac.doFinal(canonicalString.toByteArray(Charsets.UTF_8))
        val signature = encodeBase64(hmacBytes)

        return SignedHeaders(
            timestamp = timestamp,
            nonce = nonce,
            signature = signature
        )
    }

    /**
     * Hardware-backed ECDSA signature over canonical request.
     */
    fun signHardware(payload: String): SignedHeaders {
        val timestamp = System.currentTimeMillis()
        val nonce = UUID.randomUUID().toString()
        val canonicalString = "$timestamp:$nonce:$payload"

        val signature = AndroidKeyStoreManager.signData(canonicalString.toByteArray(Charsets.UTF_8)) ?: ""
        return SignedHeaders(
            timestamp = timestamp,
            nonce = nonce,
            signature = signature
        )
    }
}
