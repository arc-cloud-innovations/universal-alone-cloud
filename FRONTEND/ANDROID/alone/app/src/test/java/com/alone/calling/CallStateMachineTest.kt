package com.alone.calling

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateMachineTest {

    @Test
    fun testDialingRingingConnectingAndActiveAreDistinct() {
        assertNotEquals(CallState.DIALING, CallState.ACTIVE)
        assertNotEquals(CallState.RINGING, CallState.ACTIVE)
        assertNotEquals(CallState.CONNECTING, CallState.ACTIVE)
        assertNotEquals(CallState.DIALING, CallState.RINGING)
        assertNotEquals(CallState.RINGING, CallState.CONNECTING)
    }

    @Test
    fun testCallVerificationIntegrity() {
        val verification = CallVerification(
            callId = "call-123",
            state = CallState.DIALING,
            number = "+919876543210",
            contactName = "It's Me",
            verified = true,
            timestamp = System.currentTimeMillis()
        )

        assertEquals(CallState.DIALING, verification.state)
        assertTrue(verification.verified)
        assertNotEquals(CallState.ACTIVE, verification.state)

        val activeVerification = verification.copy(state = CallState.ACTIVE)
        assertEquals(CallState.ACTIVE, activeVerification.state)
    }

    @Test
    fun testCallEventsDistinction() {
        val eventDialing = CallEvent(
            callId = "call-1",
            state = CallState.DIALING,
            contactName = "It's Me",
            phoneNumber = "+919876543210",
            verified = true
        )

        val eventActive = CallEvent(
            callId = "call-1",
            state = CallState.ACTIVE,
            contactName = "It's Me",
            phoneNumber = "+919876543210",
            verified = true
        )

        val eventDisconnected = CallEvent(
            callId = "call-1",
            state = CallState.DISCONNECTED,
            contactName = "It's Me",
            phoneNumber = "+919876543210",
            reason = "ended",
            verified = true
        )

        assertNotEquals(eventDialing.state, eventActive.state)
        assertEquals(CallState.DIALING, eventDialing.state)
        assertEquals(CallState.ACTIVE, eventActive.state)
        assertEquals(CallState.DISCONNECTED, eventDisconnected.state)
    }
}
