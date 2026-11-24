package com.alone.calling

import android.content.Context
import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallContactResolverTest {

    private lateinit var context: Context
    private lateinit var resolver: CallContactResolver

    // Subclass resolver with mock dataset
    private class MockCallContactResolver(
        context: Context,
        private val mockContacts: List<ContactEntry>
    ) : CallContactResolver(context) {
        override fun hasPermission(): Boolean = true
        override fun queryContactsByName(nameQuery: String): List<ContactEntry> = mockContacts
    }

    @Before
    fun setUp() {
        context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
    }

    @Test
    fun testExactContactMatch() {
        val contacts = listOf(
            ContactEntry("1", "It's Me", listOf("+919876543210")),
            ContactEntry("2", "John Doe", listOf("+1234567890"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("It's Me")

        assertTrue(result is ContactResolutionResult.Resolved)
        val resolved = result as ContactResolutionResult.Resolved
        assertEquals("It's Me", resolved.contact.displayName)
        assertEquals("+919876543210", resolved.phoneNumber)
    }

    @Test
    fun testCaseDifferencesMatch() {
        val contacts = listOf(
            ContactEntry("1", "It's Me", listOf("+919876543210"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("its me")

        assertTrue(result is ContactResolutionResult.Resolved)
        assertEquals("It's Me", (result as ContactResolutionResult.Resolved).contact.displayName)

        val upperResult = resolver.resolve("ITS ME")
        assertTrue(upperResult is ContactResolutionResult.Resolved)
        assertEquals("It's Me", (upperResult as ContactResolutionResult.Resolved).contact.displayName)
    }

    @Test
    fun testWhitespaceAndApostropheDifferencesMatch() {
        val contacts = listOf(
            ContactEntry("1", "It's Me", listOf("+919876543210"))
        )
        val resolver = MockCallContactResolver(context, contacts)

        // Multiple spaces
        val res1 = resolver.resolve("It's   Me")
        assertTrue(res1 is ContactResolutionResult.Resolved)

        // Curly/smart apostrophe
        val res2 = resolver.resolve("It’s Me")
        assertTrue(res2 is ContactResolutionResult.Resolved)

        // Missing apostrophe
        val res3 = resolver.resolve("Its Me")
        assertTrue(res3 is ContactResolutionResult.Resolved)
    }

    @Test
    fun testEmojiContactMatch() {
        val contacts = listOf(
            ContactEntry("637", "Appu🍷", listOf("8019912705"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("Appu")

        assertTrue(result is ContactResolutionResult.Resolved)
        val resolved = result as ContactResolutionResult.Resolved
        assertEquals("Appu🍷", resolved.contact.displayName)
        assertEquals("8019912705", resolved.phoneNumber)
    }

    @Test
    fun testMultipleContactsMatchReturnsMultiple() {
        val contacts = listOf(
            ContactEntry("1", "John Smith", listOf("+1111111111")),
            ContactEntry("2", "John Adams", listOf("+2222222222"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("John")

        assertTrue("Multiple matching contacts must ask user", result is ContactResolutionResult.MultipleContacts)
        assertEquals(2, (result as ContactResolutionResult.MultipleContacts).candidates.size)
    }

    @Test
    fun testMultiplePhoneNumbersMatchReturnsMultipleNumbers() {
        val contacts = listOf(
            ContactEntry("1", "It's Me", listOf("+919876543210", "+919876543211"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("It's Me")

        assertTrue("Multiple phone numbers for one contact must ask user", result is ContactResolutionResult.MultiplePhoneNumbers)
        assertEquals(2, (result as ContactResolutionResult.MultiplePhoneNumbers).numbers.size)
    }

    @Test
    fun testContactNotFound() {
        val contacts = listOf(
            ContactEntry("1", "Alice", listOf("+1234567890"))
        )
        val resolver = MockCallContactResolver(context, contacts)
        val result = resolver.resolve("Bob")

        assertTrue(result is ContactResolutionResult.NotFound)
    }
}
