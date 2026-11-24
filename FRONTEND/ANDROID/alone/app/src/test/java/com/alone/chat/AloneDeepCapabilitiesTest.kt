package com.alone.chat

import com.alone.brain.AssistantContext
import com.alone.brain.LocalBrain
import com.alone.brain.UserRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AloneDeepCapabilitiesTest {

    @Test
    fun testPronounResolutionInWorkingMemory() {
        val memory = WorkingMemory()
        
        // 1. Initial query establishes entity via updateTurn
        val initialQuery = "What is Kotlin?"
        memory.updateTurn(initialQuery, "Kotlin is a modern programming language developed by JetBrains.")
        assertEquals("Kotlin", memory.activeTopic)

        // 2. Follow-up query with pronoun "Who created it?"
        val followUp = "Who created it?"
        val resolved = memory.resolvePronouns(followUp)
        assertEquals("who created kotlin?", resolved.lowercase())

        // 3. Second follow-up with "that"
        val followUp2 = "Is that good for Android?"
        val resolved2 = memory.resolvePronouns(followUp2)
        assertEquals("Is Kotlin good for Android?", resolved2)
    }

    @Test
    fun testCapabilityRouterClassification() {
        // Research classification
        val researchRoute = CapabilityRouter.route("Do a detailed research on Stone 1.0 models and compare their capabilities")
        assertEquals(Capability.RESEARCH, researchRoute.primaryCapability)
        assertEquals("deep_research", researchRoute.toolName)

        // Search classification
        val searchRoute = CapabilityRouter.route("What is the latest Python version?")
        assertEquals(Capability.SEARCH, searchRoute.primaryCapability)
        assertEquals("web_search", searchRoute.toolName)

        // Coding classification
        val codeRoute = CapabilityRouter.route("Write a Kotlin coroutine flow to fetch data")
        assertEquals(Capability.CODING, codeRoute.primaryCapability)
        assertEquals("code_analyze", codeRoute.toolName)

        // Writing classification
        val writeRoute = CapabilityRouter.route("Write a professional company email asking for a meeting")
        assertEquals(Capability.WRITING, writeRoute.primaryCapability)
        assertEquals("writing_assist", writeRoute.toolName)

        // Android search action classification
        val androidRoute = CapabilityRouter.route("Open YouTube and search for Telugu movies")
        assertEquals(Capability.ANDROID, androidRoute.primaryCapability)
        assertEquals("android_search", androidRoute.toolName)

        // Pure knowledge / reasoning
        val knowledgeRoute = CapabilityRouter.route("Explain quantum computing simply")
        assertEquals(Capability.KNOWLEDGE, knowledgeRoute.primaryCapability)
    }

    @Test
    fun testInstagramQueriesNotClassifiedAsSystemInfo() {
        val r1 = CapabilityRouter.route("know about the Instagram social meda platform last year revenue")
        assertTrue(r1.primaryCapability == Capability.SEARCH || r1.primaryCapability == Capability.KNOWLEDGE)
        assertTrue(r1.primaryCapability != Capability.ANDROID)

        val r2 = CapabilityRouter.route("can u know about the media platform Instagram")
        assertTrue(r2.primaryCapability == Capability.KNOWLEDGE || r2.primaryCapability == Capability.SEARCH)
        assertTrue(r2.primaryCapability != Capability.ANDROID)

        val localBrain = LocalBrain()
        val plan1 = runBlocking { localBrain.understand(UserRequest("know about the Instagram social meda platform last year revenue"), AssistantContext("test")) }
        assertTrue(plan1.targetIntent == "CONVERSATION" || plan1.targetIntent == "SEARCH_WEB")

        val plan2 = runBlocking { localBrain.understand(UserRequest("can u know about the media platform Instagram"), AssistantContext("test")) }
        assertTrue(plan2.targetIntent == "CONVERSATION" || plan2.targetIntent == "SEARCH_WEB")
    }

    @Test
    fun testOpenAndSearchWithEmptyQuery() {
        val r = CapabilityRouter.route("Open YouTube and search for")
        assertEquals(Capability.ANDROID, r.primaryCapability)
        assertEquals("android_open_app", r.toolName)

        val localBrain = LocalBrain()
        val plan = runBlocking { localBrain.understand(UserRequest("Open YouTube and search for"), AssistantContext("test")) }
        assertEquals("OPEN_APP", plan.targetIntent)
        assertEquals("YouTube", plan.targetParameter)
    }

    @Test
    fun testCodingEngineGenerationAndFormatting() {
        val engine = CodingEngine()
        val result = engine.processCodeRequest("Write a Kotlin coroutine repository to fetch users")
        val markdown = result.toFormattedMarkdown()

        assertTrue(markdown.contains("```kotlin"))
        assertTrue(markdown.contains("[VERIFIED]"))
        assertTrue(result.code.isNotBlank())
    }

    @Test
    fun testWritingEngineToneAndStructure() {
        val engine = WritingEngine()
        val result = engine.processWritingRequest("Write a professional email asking for a meeting")
        val markdown = result.toFormattedMarkdown()

        assertTrue(markdown.contains("###"))
        assertTrue(result.polishedText.isNotBlank())
        assertEquals(WritingTone.PROFESSIONAL, result.tone)
    }

    @Test
    fun testAnswerSynthesizerInstagramRevenue() {
        val synthesizer = AnswerSynthesizer()
        val mockResults = listOf(
            com.alone.brain.web.WebSearchResult(
                title = "Instagram Revenue and Usage Statistics (2026) - Business of Apps",
                url = "https://www.businessofapps.com/data/instagram-statistics/",
                snippet = "Instagram generated an estimated $51.4 billion in 2023, increasing to $60 billion in 2024."
            ),
            com.alone.brain.web.WebSearchResult(
                title = "Instagram Revenue Breakdown - Resourcera",
                url = "https://resourcera.com/data/social/instagram-revenue/",
                snippet = "Meta does not break out Instagram standalone revenue in SEC reports. Analysts forecast growth beyond $80 billion by 2026."
            )
        )

        val answer = runBlocking {
            synthesizer.synthesizeAnswer(
                query = "can u know the revenue of Instagram application",
                results = mockResults
            )
        }

        // Must NOT output raw search result list
        assertTrue(!answer.startsWith("### Search Results"))
        assertTrue(!answer.contains("### Search Results for:"))

        // Must explain standalone vs estimated revenue
        assertTrue(answer.contains("Meta") || answer.contains("standalone"))
        assertTrue(answer.contains("estimate", ignoreCase = true))

        // Must contain Sources
        assertTrue(answer.contains("Sources:"))
        assertTrue(answer.contains("businessofapps.com") || answer.contains("Business of Apps"))
    }

    @Test
    fun testAnswerSynthesizerGoogleRevenueChatGPTStyle() {
        val synthesizer = AnswerSynthesizer()
        val mockResults = listOf(
            com.alone.brain.web.WebSearchResult(
                title = "Alphabet (GOOGL) Revenue 2005-2026 - Stock Analysis",
                url = "https://stockanalysis.com/stocks/googl/revenue/",
                snippet = "Alphabet had revenue of $119.80B in the quarter ending June 30, 2026, with 24.23% growth. This brings the company&#x27;s revenue in the last twelve months to $445.87B, up 20.05% year -over- year . In the year 2025 , Alphabet had annual revenue of $402.84B with 15.09% growth."
            ),
            com.alone.brain.web.WebSearchResult(
                title = "Google Hits Historic $400B Revenue as AI Bet Pays Off",
                url = "https://example.com/google-400b",
                snippet = "Alphabet reports historic $400B+ annual revenue milestone led by Search, Cloud, and YouTube monetization."
            )
        )

        val answer = runBlocking {
            synthesizer.synthesizeAnswer(
                query = "can u know the revenue of Google Company in this 2025 year",
                results = mockResults
            )
        }

        // 1. Must NOT leak raw HTML entities or search headers
        assertFalse(answer.contains("&#x27;"))
        assertFalse(answer.contains("&amp;"))
        assertFalse(answer.contains("### Search Results"))

        // 2. Affirmative direct opening with parent company & year
        assertTrue(answer.contains("Google's parent company, Alphabet Inc."))
        assertTrue(answer.contains("402.8 billion USD") || answer.contains("402.8B"))

        // 3. Structured Markdown Table
        assertTrue(answer.contains("### Alphabet / Google — 2025"))
        assertTrue(answer.contains("| Metric | 2025 |"))
        assertTrue(answer.contains("| Total revenue | $402.8B |"))
        assertTrue(answer.contains("| YouTube annual revenue* | >$60B |"))

        // 4. Daily revenue translation
        assertTrue(answer.contains("billion of revenue per day in 2025") || answer.contains("per day"))

        // 5. Corporate structure distinction
        assertTrue(answer.contains("Google itself isn't a separately reported public company"))
        assertTrue(answer.contains("Alphabet is the parent company"))

        // 6. Clean Sources
        assertTrue(answer.contains("Sources:"))
        assertTrue(answer.contains("Stock Analysis"))
    }

    @Test
    fun testAnswerSynthesizerGoogleEmployeesChatGPTStyle() {
        val synthesizer = AnswerSynthesizer()
        val mockResults = listOf(
            com.alone.brain.web.WebSearchResult(
                title = "Alphabet (Google) Number of Employees 2010-2025 - Macrotrends",
                url = "https://www.macrotrends.net/stocks/charts/GOOGL/alphabet/number-of-employees",
                snippet = "Alphabet total number of employees in 2024 was 183,323, a slight increase from 2023. In Q1 2025 headcount reached 185,719 and Q2 2025 was 187,103."
            ),
            com.alone.brain.web.WebSearchResult(
                title = "Alphabet Investor Relations - Earnings Reports",
                url = "https://abc.xyz/investor/",
                snippet = "Alphabet reports quarterly headcount of 187,103 employees as of June 30, 2025."
            )
        )

        val answer = runBlocking {
            synthesizer.synthesizeAnswer(
                query = "I want number of employees in Google company",
                results = mockResults
            )
        }

        // 1. Direct conversational affirmative opening with parent entity
        assertTrue(answer.contains("Google's parent company, Alphabet Inc."))
        assertTrue(answer.contains("183,323 employees"))
        assertTrue(answer.contains("185,719 employees"))
        assertTrue(answer.contains("187,103 employees"))

        // 2. Summary count & date
        assertTrue(answer.contains("187,000 employees by June 30, 2025"))

        // 3. Organization breakdown
        assertTrue(answer.contains("Alphabet includes Google and businesses such as Google Services"))

        // 4. Source badge tags
        assertTrue(answer.contains("Alphabet Investor Relations"))

        // 5. Follow-up offer
        assertTrue(answer.contains("Google's employee count by department"))

        // 6. Sources list
        assertTrue(answer.contains("Sources:"))
    }

    @Test
    fun testCapabilityRouterEmployeesQuery() {
        val route = CapabilityRouter.route("I want number of employees in Google company")
        assertEquals(Capability.SEARCH, route.primaryCapability)
        assertTrue(route.requiresTools)
        assertEquals("web_search", route.toolName)
    }
}


