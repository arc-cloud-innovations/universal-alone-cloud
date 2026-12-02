package com.alone.auth

import org.junit.Assert.*
import org.junit.Test

class SupabaseAuthManagerTest {

    @Test
    fun testDefaultSupabaseConfig() {
        assertEquals("https://rikhxcqwtnljurvrulyv.supabase.co", SupabaseAuthManager.DEFAULT_SUPABASE_URL)
        assertEquals("sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z", SupabaseAuthManager.DEFAULT_ANON_KEY)
    }

    @Test
    fun testSupabaseUserModel() {
        val user = SupabaseUser(
            id = "test-uuid-1234",
            email = "user@alone.ai",
            fullName = "John Doe",
            accessToken = "jwt_access_token",
            refreshToken = "jwt_refresh_token",
            isGuest = false
        )

        assertEquals("test-uuid-1234", user.id)
        assertEquals("user@alone.ai", user.email)
        assertEquals("John Doe", user.fullName)
        assertFalse(user.isGuest)
        assertEquals("jwt_access_token", user.accessToken)
    }

    @Test
    fun testGuestUserModel() {
        val guest = SupabaseUser(
            id = "guest_abc123",
            email = "guest_abc123@alone.ai",
            fullName = "Guest Explorer",
            accessToken = "guest_token_123",
            refreshToken = null,
            isGuest = true
        )

        assertTrue(guest.isGuest)
        assertEquals("Guest Explorer", guest.fullName)
        assertNull(guest.refreshToken)
    }
}
