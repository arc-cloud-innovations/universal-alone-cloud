package com.alone.calling

import com.alone.brain.IntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class CallIntentParserTest {

    @Test
    fun testDirectCallIntents() {
        val testCases = listOf(
            "Call It's Me." to "It's Me",
            "Make a call to It's Me." to "It's Me",
            "Phone It's Me." to "It's Me",
            "Dial It's Me." to "It's Me",
            "Call It's Me on the phone." to "It's Me",
            "Hey ALONE, call It's Me" to "It's Me",
            "Call Mom" to "Mom",
            "can you call Appu" to "Appu",
            "please call Appu" to "Appu",
            "call contact Appu" to "Appu",
            "call to Appu" to "Appu",
            "phone Appu" to "Appu",
            "Appu ki call chey" to "Appu"
        )

        for ((input, expectedName) in testCases) {
            val intent = IntentParser.fallbackParse(input)
            assertEquals("Expected CALL_CONTACT for \"$input\"", "CALL_CONTACT", intent.intent)
            assertEquals(expectedName, intent.target)
            assertEquals(expectedName, intent.parameters["contact_name"])
            assertEquals("DIRECT_CALL", intent.parameters["mode"])
            assertEquals(true, intent.parameters["direct_call"])
            assertEquals(false, intent.parameters["open_phone"])
            assertFalse("Confirmation must NOT be required for direct calls", intent.requires_confirmation)
        }
    }

    @Test
    fun testOpenPhoneAndFindIntent() {
        val input = "Open phone and find It's Me."
        val intent = IntentParser.fallbackParse(input)

        assertEquals("CALL_CONTACT", intent.intent)
        assertEquals("It's Me", intent.target)
        assertEquals("It's Me", intent.parameters["contact_name"])
        assertEquals("OPEN_PHONE", intent.parameters["mode"])
        assertEquals(true, intent.parameters["open_phone"])
        assertEquals(false, intent.parameters["direct_call"])
        assertFalse(intent.requires_confirmation)
    }

    @Test
    fun testOpenPhoneAndCallIntent() {
        val input = "Open phone and call It's Me."
        val intent = IntentParser.fallbackParse(input)

        assertEquals("CALL_CONTACT", intent.intent)
        assertEquals("It's Me", intent.target)
        assertEquals("It's Me", intent.parameters["contact_name"])
        assertEquals("OPEN_PHONE_AND_CALL", intent.parameters["mode"])
        assertEquals(true, intent.parameters["open_phone"])
        assertEquals(true, intent.parameters["direct_call"])
        assertFalse(intent.requires_confirmation)
    }

    @Test
    fun testIdiomsExcludedFromCalling() {
        val intent1 = IntentParser.fallbackParse("Call it off")
        assertFalse(intent1.intent == "CALL_CONTACT")

        val intent2 = IntentParser.fallbackParse("Call a taxi")
        assertFalse(intent2.intent == "CALL_CONTACT")

        val intent3 = IntentParser.fallbackParse("Call an uber")
        assertFalse(intent3.intent == "CALL_CONTACT")
    }
}
