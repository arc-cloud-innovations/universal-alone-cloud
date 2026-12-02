package com.alone.nexus.security

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

class NexusSecurityManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("alone_nexus_identity", Context.MODE_PRIVATE)
    private val random = SecureRandom()

    val brainKeyPair: KeyPair by lazy {
        getOrCreateKeyPair()
    }

    val brainPublicKeyBase64: String by lazy {
        Base64.encodeToString(brainKeyPair.public.encoded, Base64.NO_WRAP)
    }

    val brainFingerprint: String by lazy {
        computeFingerprint(brainKeyPair.public.encoded)
    }

    private fun getOrCreateKeyPair(): KeyPair {
        val pubB64 = prefs.getString("public_key", null)
        val privB64 = prefs.getString("private_key", null)
        if (pubB64 != null && privB64 != null) {
            try {
                val keyFactory = KeyFactory.getInstance("EC")
                val pubBytes = Base64.decode(pubB64, Base64.DEFAULT)
                val privBytes = Base64.decode(privB64, Base64.DEFAULT)
                val pubSpec = X509EncodedKeySpec(pubBytes)
                val privSpec = PKCS8EncodedKeySpec(privBytes)
                return KeyPair(keyFactory.generatePublic(pubSpec), keyFactory.generatePrivate(privSpec))
            } catch (e: Exception) {
                // Generate new if corrupted
            }
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        val kp = kpg.generateKeyPair()
        prefs.edit()
            .putString("public_key", Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP))
            .putString("private_key", Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP))
            .apply()
        return kp
    }

    fun signData(data: String): String {
        return try {
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(brainKeyPair.private)
            signer.update(data.toByteArray(Charsets.UTF_8))
            val sigBytes = signer.sign()
            Base64.encodeToString(sigBytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            ""
        }
    }

    fun generatePairingCode(): String {
        val num = random.nextInt(900000) + 100000
        return "ALN-$num"
    }

    fun generateNonce(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP)
    }

    fun computeFingerprint(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(bytes)
        return "SHA256:" + digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun verifySignature(
        publicKeyBase64: String,
        data: String,
        signatureBase64: String
    ): Boolean {
        return try {
            val keyBytes = Base64.decode(publicKeyBase64, Base64.DEFAULT)
            val keyFactory = KeyFactory.getInstance("EC")
            val pubKey = keyFactory.generatePublic(X509EncodedKeySpec(keyBytes))

            val sigBytes = Base64.decode(signatureBase64, Base64.DEFAULT)
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initVerify(pubKey)
            signer.update(data.toByteArray(Charsets.UTF_8))
            signer.verify(sigBytes)
        } catch (e: Exception) {
            false
        }
    }
}
