package com.alone

import com.alone.agent.screen.*
import org.junit.Assert.*
import org.junit.Test

class LiveScreenStateTest {

    @Test
    fun testSemanticMatchAndCapabilityDiscovery() {
        val elements = listOf(
            UiElement(
                text = "Wi-Fi",
                contentDescription = "",
                className = "android.widget.TextView",
                role = UiElementRole.TEXT_VIEW
            ),
            UiElement(
                text = "Use Wi-Fi",
                contentDescription = "Wi-Fi Switch",
                className = "android.widget.Switch",
                role = UiElementRole.SWITCH,
                checkable = true,
                isChecked = true,
                clickable = true
            ),
            UiElement(
                text = "Saved networks",
                contentDescription = "",
                className = "android.widget.Button",
                role = UiElementRole.BUTTON,
                clickable = true
            ),
            UiElement(
                text = "Network preferences",
                contentDescription = "",
                className = "android.widget.TextView",
                role = UiElementRole.TEXT_VIEW,
                clickable = true
            )
        )

        val state = LiveScreenState(
            packageName = "com.android.settings",
            appName = "Settings",
            screenTitle = "Wi-Fi",
            elements = elements
        )

        // Test capability discovery
        val capabilities = state.discoverCapabilities()
        assertTrue("Should discover toggle switch capability", capabilities.any { it.contains("Use Wi-Fi") })
        assertTrue("Should discover saved networks button", capabilities.any { it.contains("Saved networks") })
        assertTrue("Should include navigation", capabilities.any { it.contains("Navigate back") })

        // Test findBestMatch
        val switchMatch = state.findBestMatch("Wi-Fi Switch")
        assertNotNull(switchMatch)
        assertEquals(UiElementRole.SWITCH, switchMatch?.role)

        val savedMatch = state.findBestMatch("Saved networks")
        assertNotNull(savedMatch)
        assertEquals("Saved networks", savedMatch?.text)

        // Test content summary
        val summary = state.summarizeContent()
        assertTrue(summary.contains("Settings"))
        assertTrue(summary.contains("Wi-Fi"))
    }

    @Test
    fun testNotesAppCapabilitiesAndSynonyms() {
        val searchButton = UiElement(
            text = "",
            contentDescription = "Search notes",
            className = "android.widget.ImageButton",
            role = UiElementRole.IMAGE_BUTTON,
            clickable = true
        )
        val newNoteButton = UiElement(
            text = "+",
            contentDescription = "Create note",
            className = "android.widget.Button",
            role = UiElementRole.BUTTON,
            clickable = true
        )
        val noteTitleField = UiElement(
            text = "Title",
            contentDescription = "",
            className = "android.widget.EditText",
            role = UiElementRole.EDIT_TEXT,
            editable = true
        )

        val state = LiveScreenState(
            packageName = "com.google.android.keep",
            appName = "Notes",
            screenTitle = "Notes Home",
            elements = listOf(searchButton, newNoteButton, noteTitleField)
        )

        // Synonym matching for search ("magnifying glass", "find", "search")
        assertTrue(searchButton.matchesQuery("search"))
        assertTrue(searchButton.matchesQuery("find"))

        // Synonym matching for creation ("+", "new", "create", "compose")
        assertTrue(newNoteButton.matchesQuery("new note"))
        assertTrue(newNoteButton.matchesQuery("create"))
        assertTrue(newNoteButton.matchesQuery("compose"))

        // Best match from state
        val matchSearch = state.findBestMatch("search")
        assertNotNull(matchSearch)
        assertEquals("Search notes", matchSearch?.contentDescription)

        val matchNew = state.findBestMatch("new note")
        assertNotNull(matchNew)
        assertEquals("+", matchNew?.text)

        // Test Capability report
        val report = CapabilityDiscoveryEngine.buildCapabilityReport(state)
        assertTrue(report.contains("Notes"))
        assertTrue(report.contains("Search notes") || report.contains("Search"))
    }
}
