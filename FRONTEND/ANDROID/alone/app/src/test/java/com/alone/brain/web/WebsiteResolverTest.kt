package com.alone.brain.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteResolverTest {

    @Test
    fun testIsWebsiteRequest() {
        assertTrue(WebsiteResolver.isWebsiteRequest("open website of Google Search Console"))
        assertTrue(WebsiteResolver.isWebsiteRequest("open website for GitHub"))
        assertTrue(WebsiteResolver.isWebsiteRequest("go to website of Canva"))
        assertTrue(WebsiteResolver.isWebsiteRequest("open site of Notion"))
        assertTrue(WebsiteResolver.isWebsiteRequest("open official website of Stripe"))
        assertTrue(WebsiteResolver.isWebsiteRequest("go to github.com"))
        assertTrue(WebsiteResolver.isWebsiteRequest("open https://search.google.com/search-console"))
    }

    @Test
    fun testExtractTarget() {
        assertEquals("Google Search Console", WebsiteResolver.extractTarget("open website of Google Search Console"))
        assertEquals("GitHub", WebsiteResolver.extractTarget("open website for GitHub"))
        assertEquals("Canva", WebsiteResolver.extractTarget("go to website of Canva"))
        assertEquals("Notion", WebsiteResolver.extractTarget("open site of Notion"))
    }

    @Test
    fun testCuratedSitesLookup() {
        val gsc = WebsiteResolver.CURATED_SITES["google search console"]
        assertNotNull(gsc)
        assertEquals("Google Search Console", gsc?.first)
        assertEquals("https://search.google.com/search-console", gsc?.second)

        val github = WebsiteResolver.CURATED_SITES["github"]
        assertNotNull(github)
        assertEquals("GitHub", github?.first)
        assertEquals("https://github.com", github?.second)

        val canva = WebsiteResolver.CURATED_SITES["canva"]
        assertNotNull(canva)
        assertEquals("Canva", canva?.first)
        assertEquals("https://canva.com", canva?.second)

        val chatgpt = WebsiteResolver.CURATED_SITES["chatgpt"]
        assertNotNull(chatgpt)
        assertEquals("ChatGPT", chatgpt?.first)
        assertEquals("https://chatgpt.com", chatgpt?.second)
    }

    @Test
    fun testExtractDomain() {
        assertEquals("search.google.com", WebsiteResolver.extractDomain("https://search.google.com/search-console"))
        assertEquals("github.com", WebsiteResolver.extractDomain("https://github.com/alone"))
        assertEquals("canva.com", WebsiteResolver.extractDomain("https://canva.com"))
    }
}
