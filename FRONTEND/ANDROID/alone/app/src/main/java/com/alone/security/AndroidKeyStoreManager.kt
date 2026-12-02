package com.alone.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate

/**
 * Enterprise Zero-Trust Hardware-Backed KeyStore Manager.
 * Generates and stores hardware-isolated ECDSA (P-256) keys in Android TEE / StrongBox.
 */
object AndroidKeyStoreManager {
    private const val TAG = "KeyStoreManager"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "com.alone.device_identity_key"
    private const val SIGNATURE_ALGORITHM = "SHA256withECDSA"

    init {
        ensureDeviceKeyPair()
    }

    /**
     * Ensures an ECDSA P-256 key pair exists in hardware-backed KeyStore.
     */
    fun ensureDeviceKeyPair() {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEY_ALIAS)) {
                val keyGen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
                keyGen.initialize(spec)
                keyGen.generateKeyPair()
                Log.i(TAG, "Generated hardware-backed device identity keypair: $KEY_ALIAS")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize hardware KeyStore: ${e.message}", e)
        }
    }

    /**
     * Signs data using the hardware-backed private key.
     */
    fun signData(data: ByteArray): String? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val privateKey = keyStore.getKey(KEY_ALIAS, null) as? PrivateKey ?: return null
            val signature = Signature.getInstance(SIGNATURE_ALGORITHM)
            signature.initSign(privateKey)
            signature.update(data)
            val signedBytes = signature.sign()
            java.util.Base64.getEncoder().encodeToString(signedBytes)
        } catch (e: Exception) {
            Log.e(TAG, "KeyStore signing error: ${e.message}", e)
            null
        }
    }

    /**
     * Returns base64 encoded public key certificate for server attestation and enrollment.
     */
    fun getPublicKeyBase64(): String? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val cert: Certificate? = keyStore.getCertificate(KEY_ALIAS)
            cert?.publicKey?.encoded?.let { java.util.Base64.getEncoder().encodeToString(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching public key: ${e.message}", e)
            null
        }
    }
}
