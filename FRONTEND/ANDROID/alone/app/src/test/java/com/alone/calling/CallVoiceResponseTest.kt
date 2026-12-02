package com.alone.calling

import org.junit.Assert.assertEquals
import org.junit.Test

class CallVoiceResponseTest {

    @Test
    fun testVoiceResponses() {
        assertEquals("Calling It's Me.", CallVoiceResponse.forInitiated("It's Me"))
        assertEquals("It's Me's phone is ringing.", CallVoiceResponse.forRinging("It's Me"))
        assertEquals("Call connected.", CallVoiceResponse.forConnected())
        assertEquals("The call has ended.", CallVoiceResponse.forDisconnected("It's Me", "ended"))
        assertEquals("The call was rejected.", CallVoiceResponse.forDisconnected("It's Me", "rejected"))
        assertEquals("It's Me didn't answer.", CallVoiceResponse.forDisconnected("It's Me", "no_answer"))
        assertEquals("The line is busy.", CallVoiceResponse.forDisconnected("It's Me", "busy"))
        assertEquals("I couldn't start the call.", CallVoiceResponse.forFailure())
        assertEquals("I found multiple contacts named It's Me. Which one do you mean?", CallVoiceResponse.forMultipleContacts("It's Me"))
        assertEquals("Which number should I call?", CallVoiceResponse.forMultiplePhoneNumbers())
        assertEquals("I couldn't find that contact.", CallVoiceResponse.forContactNotFound())
    }
}
