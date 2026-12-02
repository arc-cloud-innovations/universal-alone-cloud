package com.alone.brain

import com.alone.assistant.results.ResultType
import com.alone.brain.person.PersonProfileRegistry
import org.junit.Assert.*
import org.junit.Test

class PersonProfileTest {

    @Test
    fun testSatyaNadellaProfileMatchesWikipediaInfobox() {
        val profile = PersonProfileRegistry.findProfile("Satya Nadella")
        assertNotNull("Satya Nadella profile must exist in registry", profile)

        assertEquals("Satya Nadella", profile!!.name)
        assertEquals("Chairman and CEO of Microsoft", profile.headline)
        assertNotNull(profile.imageUrl)
        assertTrue(profile.imageUrl!!.isNotBlank())

        val attrMap = profile.attributes.toMap()
        assertTrue(attrMap.containsKey("Born"))
        assertTrue(attrMap.containsKey("Citizenship"))
        assertTrue(attrMap.containsKey("Education"))
        assertTrue(attrMap.containsKey("Occupation"))
        assertTrue(attrMap.containsKey("Title"))
        assertTrue(attrMap.containsKey("Predecessor"))
        assertTrue(attrMap.containsKey("Spouse"))
        assertTrue(attrMap.containsKey("Children"))
        assertTrue(attrMap.containsKey("Awards"))

        assertTrue(attrMap["Born"]!!.contains("Hyderabad"))
        assertTrue(attrMap["Education"]!!.contains("Manipal"))
        assertTrue(attrMap["Title"]!!.contains("Microsoft"))
        assertTrue(attrMap["Predecessor"]!!.contains("Steve Ballmer"))
    }

    @Test
    fun testIsPersonQueryDetection() {
        assertTrue(PersonProfileRegistry.isPersonQuery("Satya Nadella"))
        assertTrue(PersonProfileRegistry.isPersonQuery("who is satya nadella"))
        assertTrue(PersonProfileRegistry.isPersonQuery("tell me about satya nadella"))
        assertTrue(PersonProfileRegistry.isPersonQuery("Sundar Pichai"))
        assertTrue(PersonProfileRegistry.isPersonQuery("Elon Musk"))
        assertTrue(PersonProfileRegistry.isPersonQuery("who is Mark Zuckerberg"))

        assertFalse(PersonProfileRegistry.isPersonQuery("what is weather today"))
        assertFalse(PersonProfileRegistry.isPersonQuery("open camera"))
    }

    @Test
    fun testProfileToAssistantResult() {
        val profile = PersonProfileRegistry.findProfile("Satya Nadella")!!
        val assistantResult = profile.toAssistantResult()

        assertEquals(ResultType.PERSON, assistantResult.type)
        assertEquals("Satya Nadella", assistantResult.title)
        assertEquals(profile.imageUrl, assistantResult.imageUrl)
        assertTrue(assistantResult.items.isNotEmpty())
        assertTrue(assistantResult.items.any { it.title == "Born" })
        assertTrue(assistantResult.items.any { it.title == "Title" })
        assertTrue(assistantResult.items.any { it.title == "Education" })
    }

    @Test
    fun testProfileToMarkdownInfobox() {
        val profile = PersonProfileRegistry.findProfile("Satya Nadella")!!
        val markdown = profile.toMarkdownInfobox()

        assertTrue(markdown.contains("![Satya Nadella]"))
        assertTrue(markdown.contains("| Attribute | Details |"))
        assertTrue(markdown.contains("| **Born** |"))
        assertTrue(markdown.contains("| **Title** |"))
        assertTrue(markdown.contains("| **Education** |"))
    }

    @Test
    fun testDynamicSnippetExtraction() {
        val snippets = listOf(
            "Sundar Pichai (born June 10, 1972) is an Indian-American business executive. He is the CEO of Alphabet and Google.",
            "Education: Indian Institute of Technology Kharagpur, Stanford University, Wharton School."
        )

        val profile = PersonProfileRegistry.extractFromSnippets("Sundar Pichai", snippets)
        assertNotNull(profile)
        assertEquals("Sundar Pichai", profile.name)
        val attrMap = profile.attributes.toMap()
        assertTrue(attrMap.containsKey("Born") || attrMap.containsKey("Title") || attrMap.containsKey("Education"))
    }

    @Test
    fun testApjAbdulKalamProfileAndSpeechExtraction() {
        // Query variations must all resolve to Dr. Kalam
        val profile1 = PersonProfileRegistry.findProfile("APJ Abdul Kalam")
        val profile2 = PersonProfileRegistry.findProfile("A. P. J. Abdul Kalam")
        val profile3 = PersonProfileRegistry.findProfile("Abdul Kalam")

        assertNotNull(profile1)
        assertNotNull(profile2)
        assertNotNull(profile3)
        assertEquals("A. P. J. Abdul Kalam", profile1!!.name)

        // Exact text from user screenshot
        val rawText = """
            A. P. J. Abdul Kalam

            Avul Pakir Jainulabdeen Abdul Kalam was born on 15 October 1931 to a Tamil Muslim family in the pilgrimage center of Rameswaram on Pamban Island, Madras Presidency (now in the Indian state of Tamil Nadu). [4][5] His father, Jainulabdeen Marakayar, was a boat owner and imam of a local mosque, [6] and his mother, Ashiamma, was a housewife. [7][8] His father owned a boat that ferried Hindu...

            Sources:
            • [Official site](http://www.abdulkalam.nic.in/profile.html)
            • [A. P. J. Abdul Kalam - Wikipedia](https://en.wikipedia.org/wiki/A._P._J._Abdul_Kalam)
        """.trimIndent()

        val spokenSummary = com.alone.speech.NaturalVoiceSpeechFormatter.extractSpeechSummary(rawText)

        // Must NOT truncate after "A."
        assertFalse("Speech must not be just 'A.'", spokenSummary == "A.")
        assertFalse("Speech must not be cut off at initials", spokenSummary.length < 20)
        assertTrue("Speech must contain full surname or birth detail", spokenSummary.contains("Kalam") || spokenSummary.contains("born"))
        assertFalse("Speech must not contain citation brackets [4][5]", spokenSummary.contains("[4][5]"))
        assertFalse("Speech must not contain raw sources footer", spokenSummary.contains("http://"))
    }

    @Test
    fun testSpeechSummaryPreservesInitialsAndAbbreviations() {
        val testText = "Dr. A. P. J. Abdul Kalam was an Indian aerospace scientist and statesman who served as the 11th President of India from 2002 to 2007. He was known as the Missile Man of India."
        val summary = com.alone.speech.NaturalVoiceSpeechFormatter.extractSpeechSummary(testText)

        assertFalse("Must not stop after Dr.", summary == "Dr.")
        assertFalse("Must not stop after A.", summary == "Dr. A.")
        assertTrue("Must include complete sentence", summary.contains("President of India"))
    }
}
