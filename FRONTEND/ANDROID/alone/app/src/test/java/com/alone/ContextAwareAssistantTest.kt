package com.alone

import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType
import com.alone.brain.IntentParser
import com.alone.brain.response.ConversationContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit test suite for ALONE Context-Aware Conversational Assistant.
 * Verifies:
 * 1. Intent classification for files, contacts, calendar, screen analysis, and confirmations.
 * 2. Multi-turn follow-up resolution against recently displayed result items.
 * 3. Two-stage action confirmation flows (staging -> confirmation -> execution / cancellation).
 * 4. Structured AssistantResult creation and natural voice explanation generation.
 * 5. Graceful handling of empty or unpermitted queries.
 */
class ContextAwareAssistantTest {

    private lateinit var contextEngine: ConversationContext

    @Before
    fun setUp() {
        contextEngine = ConversationContext()
    }

    // -------------------------------------------------------------
    // 1. Intent Classification Tests
    // -------------------------------------------------------------

    @Test
    fun testFileSearchIntentClassification() {
        val intent1 = IntentParser.fallbackParse("find the presentation i worked on yesterday")
        assertEquals("SEARCH_FILES", intent1.intent)
        assertTrue(intent1.target?.contains("presentation") == true || intent1.parameters["query"] != null)

        val intent2 = IntentParser.fallbackParse("find my marketing presentation")
        assertEquals("SEARCH_FILES", intent2.intent)

        val intent3 = IntentParser.fallbackParse("find files about marketing")
        assertEquals("SEARCH_FILES", intent3.intent)

        val intent4 = IntentParser.fallbackParse("show my documents")
        assertEquals("SEARCH_FILES", intent4.intent)
    }

    @Test
    fun testContactSearchIntentClassification() {
        val intent1 = IntentParser.fallbackParse("find John's address")
        assertEquals("SEARCH_CONTACTS", intent1.intent)
        assertEquals("john", intent1.target?.lowercase())

        val intent2 = IntentParser.fallbackParse("find contact for Sarah")
        assertEquals("SEARCH_CONTACTS", intent2.intent)
        assertEquals("sarah", intent2.target?.lowercase())

        val intent3 = IntentParser.fallbackParse("call Alex")
        assertEquals("CALL_CONTACT", intent3.intent)
        assertEquals("alex", intent3.target?.lowercase())
    }

    @Test
    fun testCalendarIntentClassification() {
        val intentSearch = IntentParser.fallbackParse("what's on my calendar")
        assertEquals("SEARCH_CALENDAR", intentSearch.intent)

        val intentSchedule = IntentParser.fallbackParse("schedule a meeting tomorrow at 4 pm")
        assertEquals("CREATE_CALENDAR_EVENT", intentSchedule.intent)
        assertTrue(intentSchedule.requires_confirmation)

        val intentCreate = IntentParser.fallbackParse("create a calendar event for this date")
        assertEquals("CREATE_CALENDAR_EVENT", intentCreate.intent)
        assertTrue(intentCreate.requires_confirmation)
    }

    @Test
    fun testScreenAnalysisIntentClassification() {
        val intent1 = IntentParser.fallbackParse("what is this page about")
        assertEquals("ANALYZE_SCREEN", intent1.intent)

        val intent2 = IntentParser.fallbackParse("explain this page")
        assertEquals("ANALYZE_SCREEN", intent2.intent)

        val intent3 = IntentParser.fallbackParse("explain this email")
        assertEquals("ANALYZE_SCREEN", intent3.intent)
    }

    @Test
    fun testQuestionIntentClassification() {
        val intent1 = IntentParser.fallbackParse("what is Apple Intelligence")
        assertEquals("ANSWER_QUESTION", intent1.intent)
        assertTrue(intent1.target?.contains("apple intelligence") == true)

        val intent2 = IntentParser.fallbackParse("tell me about siri")
        assertEquals("ANSWER_QUESTION", intent2.intent)
        assertEquals("siri", intent2.target?.lowercase())

        val intent3 = IntentParser.fallbackParse("explain quantum computing")
        assertEquals("ANSWER_QUESTION", intent3.intent)
        assertTrue(intent3.target?.contains("quantum computing") == true)

        val intent4 = IntentParser.fallbackParse("who is steve jobs")
        assertEquals("ANSWER_QUESTION", intent4.intent)
        assertEquals("steve jobs", intent4.target?.lowercase())

        val intentSiriNew = IntentParser.fallbackParse("new features of the SIRI Ai Assistant")
        assertEquals("ANSWER_QUESTION", intentSiriNew.intent)
        assertTrue(intentSiriNew.target?.lowercase()?.contains("siri") == true)

        val intentSiriFeatures = IntentParser.fallbackParse("what are the new features of siri")
        assertEquals("ANSWER_QUESTION", intentSiriFeatures.intent)
        assertTrue(intentSiriFeatures.target?.lowercase()?.contains("siri") == true)
    }

    @Test
    fun testAppleIntelligenceCardStructure() {
        // Direct test of KnowledgeAnswerProvider / Mistral Brain for the showcase query
        val provider = com.alone.tools.providers.KnowledgeAnswerProvider()
        val result = provider.answerQuestion("new features of the SIRI Ai Assistant")

        assertEquals(ResultType.WEBPAGE_OR_SUMMARY, result.type)
        assertTrue(result.title.contains("Siri") || result.title.contains("Apple"))
        assertTrue(!result.source.isNullOrBlank())
        assertTrue(result.summary.contains("Apple Intelligence") || result.summary.contains("Siri"))
        assertTrue(result.items.size >= 3)

        // Verify key point titles and source tags
        val firstPoint = result.items[0]
        assertTrue(firstPoint.title.contains("Personal Context"))
        assertTrue(firstPoint.details?.contains("Apple") == true || firstPoint.details?.contains("Mistral") == true)
        assertTrue(firstPoint.subtitle?.contains("apps", ignoreCase = true) == true || firstPoint.subtitle?.contains("messages", ignoreCase = true) == true)

        val secondPoint = result.items[1]
        assertEquals("Onscreen Awareness:", secondPoint.title)

        assertTrue(result.voiceExplanation.contains("Apple Intelligence") || result.voiceExplanation.contains("Siri"))
    }

    // -------------------------------------------------------------
    // 2. Structured AssistantResult Model Tests
    // -------------------------------------------------------------

    @Test
    fun testFileAssistantResultStructure() {
        val items = listOf(
            ResultItem(
                id = "1",
                title = "Quarterly_Review_2026.pptx",
                subtitle = "Modified yesterday • 4.2 MB",
                iconType = "FILE_PPT",
                uri = "content://media/external/files/101"
            ),
            ResultItem(
                id = "2",
                title = "Marketing_Roadmap.pdf",
                subtitle = "Modified 3 days ago • 1.1 MB",
                iconType = "FILE_PDF",
                uri = "content://media/external/files/102"
            )
        )

        val result = AssistantResult(
            type = ResultType.FILE,
            title = "Presentations & Documents",
            summary = "Found 2 files",
            items = items,
            source = "Files",
            voiceExplanation = "I found 2 files. The latest is Quarterly Review 2026.",
            actions = listOf(
                ResultAction(id = "OPEN_TOP", label = "Open Latest", actionType = "OPEN_URI", payload = items[0].uri)
            )
        )

        assertEquals(ResultType.FILE, result.type)
        assertEquals(2, result.items.size)
        assertEquals("Quarterly_Review_2026.pptx", result.items[0].title)
        assertFalse(result.requiresConfirmation)
        assertTrue(result.voiceExplanation.contains("Quarterly Review 2026"))
    }

    @Test
    fun testContactAssistantResultStructure() {
        val contactItem = ResultItem(
            id = "c1",
            title = "John Doe",
            subtitle = "+1 555-0199",
            details = "johndoe@example.com",
            iconType = "CONTACT"
        )

        val result = AssistantResult(
            type = ResultType.PERSON,
            title = "John Doe",
            summary = "Contact found",
            items = listOf(contactItem),
            source = "Contacts",
            voiceExplanation = "Here is John Doe's phone number and email.",
            actions = listOf(
                ResultAction(id = "CALL", label = "Call", actionType = "DIAL", payload = "+1 555-0199"),
                ResultAction(id = "MESSAGE", label = "Message", actionType = "SMS", payload = "+1 555-0199")
            )
        )

        assertEquals(ResultType.PERSON, result.type)
        assertEquals(1, result.items.size)
        assertEquals(2, result.actions.size)
        assertEquals("DIAL", result.actions[0].actionType)
    }

    // -------------------------------------------------------------
    // 3. Multi-Turn Follow-Up Resolution Tests
    // -------------------------------------------------------------

    @Test
    fun testFollowUpOpenLatestFileResolution() {
        // User searched files first:
        val fileItems = listOf(
            ResultItem(
                id = "doc1",
                title = "Budget_Q4.pptx",
                subtitle = "Modified 2 hours ago",
                iconType = "FILE_PPT",
                uri = "content://media/external/files/999"
            ),
            ResultItem(
                id = "doc2",
                title = "Budget_Q3.pptx",
                subtitle = "Modified last month",
                iconType = "FILE_PPT",
                uri = "content://media/external/files/888"
            )
        )

        val result = AssistantResult(
            type = ResultType.FILE,
            title = "Files",
            items = fileItems,
            voiceExplanation = "Found 2 files."
        )

        contextEngine.recordResult(result)

        // User follows up: "Open the latest one"
        val followUp = contextEngine.resolveFollowUp("Open the latest one", com.alone.agent.screen.LiveScreenState())
        assertNotNull(followUp)
        assertEquals("OPEN_RESULT_ITEM", followUp?.intent)
        assertEquals("content://media/external/files/999", followUp?.parameters?.get("uri"))
        assertEquals("Budget_Q4.pptx", followUp?.target)
    }

    @Test
    fun testFollowUpCallContactResolution() {
        // User searched for contact:
        val contactResult = AssistantResult(
            type = ResultType.PERSON,
            title = "Sarah Jenkins",
            items = listOf(
                ResultItem(
                    id = "p1",
                    title = "Sarah Jenkins",
                    subtitle = "+1 555-0144",
                    iconType = "CONTACT"
                )
            ),
            voiceExplanation = "Found Sarah Jenkins."
        )

        contextEngine.recordResult(contactResult)

        // User follows up: "Call her"
        val followUp = contextEngine.resolveFollowUp("Call her", com.alone.agent.screen.LiveScreenState())
        assertNotNull(followUp)
        assertEquals("CALL_CONTACT", followUp?.intent)
        assertEquals("Sarah Jenkins", followUp?.target)
        assertEquals("+1 555-0144", followUp?.parameters?.get("phone"))
    }

    @Test
    fun testActionConfirmationFlow() {
        // Staged event pending user approval
        val stagedEvent = AssistantResult(
            type = ResultType.ACTION_CONFIRMATION,
            title = "Marketing Strategy Review",
            summary = "Tomorrow at 4:00 PM",
            requiresConfirmation = true,
            voiceExplanation = "I staged Marketing Strategy Review for tomorrow at 4 PM. Should I add it to your calendar?",
            items = listOf(
                ResultItem(
                    id = "staged_1",
                    title = "Marketing Strategy Review",
                    subtitle = "Tomorrow, 4:00 PM",
                    metadata = mapOf("title" to "Marketing Strategy Review", "startTime" to 1726675200000L)
                )
            )
        )

        contextEngine.recordResult(stagedEvent)
        assertNotNull(contextEngine.pendingActionConfirmation)

        // User says: "Yes, do it"
        val confirmIntent = contextEngine.resolveFollowUp("Yes, do it", com.alone.agent.screen.LiveScreenState())
        assertNotNull(confirmIntent)
        assertEquals("CONFIRM_ACTION", confirmIntent?.intent)
        assertEquals("Marketing Strategy Review", confirmIntent?.target)
        assertEquals(true, confirmIntent?.parameters?.get("confirmed"))

        // Confirmation should now be consumed
        assertNull(contextEngine.pendingActionConfirmation)
    }

    @Test
    fun testActionCancellationFlow() {
        // Staged event
        val stagedEvent = AssistantResult(
            type = ResultType.ACTION_CONFIRMATION,
            title = "Weekly Standup",
            requiresConfirmation = true,
            voiceExplanation = "Should I schedule Weekly Standup?"
        )

        contextEngine.recordResult(stagedEvent)
        assertNotNull(contextEngine.pendingActionConfirmation)

        // User says: "Cancel it"
        val cancelIntent = contextEngine.resolveFollowUp("Cancel it", com.alone.agent.screen.LiveScreenState())
        assertNotNull(cancelIntent)
        assertEquals("CANCEL_ACTION", cancelIntent?.intent)

        // Confirmation should now be cleared
        assertNull(contextEngine.pendingActionConfirmation)
    }

    @Test
    fun testGracefulEmptyFileResultHandling() {
        val emptyResult = AssistantResult(
            type = ResultType.FILE,
            title = "Files",
            summary = "No files found",
            isSuccess = false,
            items = emptyList(),
            voiceExplanation = "I couldn't find any presentations matching your query."
        )

        assertFalse(emptyResult.isSuccess)
        assertTrue(emptyResult.items.isEmpty())
        assertEquals("I couldn't find any presentations matching your query.", emptyResult.voiceExplanation)
    }
}
