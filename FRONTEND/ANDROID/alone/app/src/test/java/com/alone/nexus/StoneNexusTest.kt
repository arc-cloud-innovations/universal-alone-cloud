package com.alone.nexus

import com.alone.nexus.model.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class StoneNexusTest {

    @Test
    fun testChallengeModelCreation() {
        val challenge = PairingChallenge(
            pairingCode = "ALN-123456",
            nonce = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            expiresAt = System.currentTimeMillis() + 300000,
            host = "192.168.1.100",
            port = 8765,
            brainFingerprint = "SHA256:7f8a9b1c2d3e4f5a"
        )
        assertNotNull(challenge.pairingId)
        assertEquals("ALN-123456", challenge.pairingCode)
        assertEquals(8765, challenge.port)
        assertTrue(challenge.expiresAt > System.currentTimeMillis())
    }

    @Test
    fun testDeviceIdentityProofAndSignatureVerification() {
        // 1. Generate client keypair (simulating Mac client)
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val clientKeyPair = kpg.generateKeyPair()

        val pubB64 = Base64.getEncoder().encodeToString(clientKeyPair.public.encoded)

        val pairingId = "test-pid-1"
        val pairingCode = "ALN-998877"
        val nonce = "aabbccddeeff00112233445566778899"
        val timestamp = System.currentTimeMillis()
        val deviceId = "mac-agent-test"

        val dataToSign = "$pairingId:$pairingCode:$nonce:$timestamp:$deviceId"

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(clientKeyPair.private)
        signer.update(dataToSign.toByteArray(Charsets.UTF_8))
        val sigBytes = signer.sign()
        val sigB64 = Base64.getEncoder().encodeToString(sigBytes)

        val proof = DeviceIdentityProof(
            protocolVersion = "1.0",
            pairingId = pairingId,
            pairingCode = pairingCode,
            deviceId = deviceId,
            deviceName = "MacBook Pro M3",
            platform = "macOS",
            osVersion = "15.1",
            publicKey = pubB64,
            requestedScopes = listOf("status.read", "mac.notify"),
            timestamp = timestamp,
            signature = sigB64
        )

        // 2. Verify signature on authority side using public key
        val keyFactory = java.security.KeyFactory.getInstance("EC")
        val decodedPubKeyBytes = Base64.getDecoder().decode(proof.publicKey)
        val pubKey = keyFactory.generatePublic(java.security.spec.X509EncodedKeySpec(decodedPubKeyBytes))

        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(pubKey)
        verifier.update(dataToSign.toByteArray(Charsets.UTF_8))
        assertTrue("Signature must verify successfully", verifier.verify(Base64.getDecoder().decode(proof.signature)))

        // 3. Test tampered data fails verification
        val tamperedData = "$pairingId:$pairingCode:$nonce:$timestamp:tampered-device"
        val verifierTampered = Signature.getInstance("SHA256withECDSA")
        verifierTampered.initVerify(pubKey)
        verifierTampered.update(tamperedData.toByteArray(Charsets.UTF_8))
        assertFalse("Tampered signature verification must fail", verifierTampered.verify(Base64.getDecoder().decode(proof.signature)))
    }

    @Test
    fun testTrustedDeviceLifecycle() {
        val device = TrustedDevice(
            deviceId = "mac-001",
            deviceName = "Work Mac",
            platform = "macOS",
            publicKey = "pub-key",
            fingerprint = "SHA256:12345678",
            grantedScopes = listOf("status.read", "capabilities.discover"),
            status = "ACTIVE",
            activeSessionToken = "session-token-xyz"
        )

        assertEquals("ACTIVE", device.status)
        assertEquals("session-token-xyz", device.activeSessionToken)
        assertEquals(2, device.grantedScopes.size)

        // Simulate revocation
        device.status = "REVOKED"
        device.activeSessionToken = null
        assertEquals("REVOKED", device.status)
        assertNull(device.activeSessionToken)
    }
}
