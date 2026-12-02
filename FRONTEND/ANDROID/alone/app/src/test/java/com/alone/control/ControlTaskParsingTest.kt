package com.alone.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlTaskParsingTest {

    private val router = ControlStoneRouter()

    @Test
    fun testParseStandardUserRequest() {
        val query = "Hey ALONE, open YouTube, search for AI Introduction and play any one."
        assertTrue(router.isControlRequest(query))

        val task = router.routeToTask(query)
        assertNotNull(task)
        assertEquals("application_control", task!!.domain)
        assertEquals("YouTube", task.application.name)
        assertEquals("com.google.android.youtube", task.application.packageName)
        assertEquals("search_and_play", task.intent)
        assertEquals("AI Introduction", task.parameters["query"])
        assertEquals("any", task.parameters["selection"])
    }

    @Test
    fun testParseSearchTeluguMovies() {
        val query = "Search YouTube for Telugu movies and play one"
        assertTrue(router.isControlRequest(query))

        val task = router.routeToTask(query)
        assertNotNull(task)
        assertEquals("Telugu movies", task!!.parameters["query"])
        assertEquals("any", task.parameters["selection"])
    }

    @Test
    fun testParseFirstResultSelection() {
        val query = "Open YouTube and play the first result for AI Introduction"
        assertTrue(router.isControlRequest(query))

        val task = router.routeToTask(query)
        assertNotNull(task)
        assertEquals("AI Introduction", task!!.parameters["query"])
        assertEquals("first", task.parameters["selection"])
    }

    @Test
    fun testParseTapSearchOptionAndSearchTeluguSongs() {
        val query = "tap on search option and search for the telugu songs"
        assertTrue(router.isControlRequest(query, "com.google.android.youtube"))

        val task = router.routeToTask(query, "com.google.android.youtube")
        assertNotNull(task)
        assertEquals("YouTube", task!!.application.name)
        assertEquals("telugu songs", task.parameters["query"])
    }

    @Test
    fun testParseTapSearchAndSearchTeluguSongs() {
        val query = "tap search and search for telugu songs"
        assertTrue(router.isControlRequest(query, "com.google.android.youtube"))

        val task = router.routeToTask(query, "com.google.android.youtube")
        assertNotNull(task)
        assertEquals("YouTube", task!!.application.name)
        assertEquals("telugu songs", task.parameters["query"])
    }

    @Test
    fun testNonControlQueryIgnored() {
        val query = "What is the capital of France?"
        assertTrue(!router.isControlRequest(query))
    }
}
