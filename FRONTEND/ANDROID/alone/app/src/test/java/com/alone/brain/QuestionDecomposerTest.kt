package com.alone.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionDecomposerTest {

    @Test
    fun testTypoNormalization() {
        val raw = "I need Technogoy Defination for retrival and artifical intellegence"
        val normalized = QuestionDecomposer.normalizeSpelling(raw)
        assertEquals("I need technology definition for retrieval and artificial intelligence", normalized)
    }

    @Test
    fun testDecomposeINeedTechnogoyDefinationForRAGAI() {
        val query = "I need Technogoy Defination for RAG AI"
        val decomposed = QuestionDecomposer.decompose(query)

        assertTrue("Should be recognized as informational inquiry", decomposed.isInformational)
        assertEquals("RAG AI", decomposed.coreSubject)
        assertEquals("Technology", decomposed.domain)
        assertEquals("Definition", decomposed.aspect)
        assertEquals("RAG AI — Technology Definition", decomposed.structuredTitle)
        assertTrue(decomposed.searchOptimizedQuery.contains("RAG AI"))
        assertTrue(decomposed.searchOptimizedQuery.contains("Retrieval Augmented Generation"))
        assertTrue(decomposed.searchOptimizedQuery.contains("Technology"))
        assertTrue(decomposed.searchOptimizedQuery.contains("Definition"))
    }

    @Test
    fun testDecomposeCanUKnowAboutTechnologyDefinationForRAGAI() {
        val query = "can u know about the Technology Defination for RAG AI"
        val decomposed = QuestionDecomposer.decompose(query)

        assertTrue("Should be recognized as informational inquiry", decomposed.isInformational)
        assertEquals("RAG AI", decomposed.coreSubject)
        assertEquals("Technology", decomposed.domain)
        assertEquals("Definition", decomposed.aspect)
        assertEquals("RAG AI — Technology Definition", decomposed.structuredTitle)
    }

    @Test
    fun testDecomposeDirectTechnologyDefinitionForRAGAI() {
        val query = "Technology Definition for RAG AI"
        val decomposed = QuestionDecomposer.decompose(query)

        assertEquals("RAG AI", decomposed.coreSubject)
        assertEquals("Technology", decomposed.domain)
        assertEquals("Definition", decomposed.aspect)
        assertEquals("RAG AI — Technology Definition", decomposed.structuredTitle)
    }

    @Test
    fun testDecomposeDefinitionOfSubjectInDomain() {
        val query = "Definition of RAG AI in Technology"
        val decomposed = QuestionDecomposer.decompose(query)

        assertEquals("RAG AI", decomposed.coreSubject)
        assertEquals("Technology", decomposed.domain)
        assertEquals("Definition", decomposed.aspect)
    }

    @Test
    fun testDecomposeSimpleWhatIsQuestion() {
        val query = "What is RAG AI?"
        val decomposed = QuestionDecomposer.decompose(query)

        assertTrue(decomposed.isInformational)
        assertEquals("RAG AI", decomposed.coreSubject)
    }

    @Test
    fun testExtractCoreSubject() {
        val subject1 = QuestionDecomposer.extractCoreSubject("I need Technogoy Defination for RAG AI")
        assertEquals("RAG AI", subject1)

        val subject2 = QuestionDecomposer.extractCoreSubject("can u know about the Technology Defination for RAG AI")
        assertEquals("RAG AI", subject2)
    }

    @Test
    fun testInformationalQuestionDetection() {
        assertTrue(QuestionDecomposer.isInformationalQuestion("I need Technogoy Defination for RAG AI"))
        assertTrue(QuestionDecomposer.isInformationalQuestion("can u know about the Technology Defination for RAG AI"))
        assertTrue(QuestionDecomposer.isInformationalQuestion("tell me about RAG"))
        assertTrue(QuestionDecomposer.isInformationalQuestion("what is retrieval augmented generation?"))
        assertTrue(QuestionDecomposer.isInformationalQuestion("which programming languages are popular in AI"))
    }

    @Test
    fun testDecomposeWhichProgrammingLanguagesArePopularInAi() {
        val query = "which programming languages are popular in AI"
        val decomposed = QuestionDecomposer.decompose(query)

        assertTrue(decomposed.isInformational)
        assertEquals("Programming Languages in AI", decomposed.coreSubject)
        assertEquals("Artificial Intelligence", decomposed.domain)
        assertEquals("Popular Languages", decomposed.aspect)
        assertTrue(decomposed.searchOptimizedQuery.contains("programming languages"))
        assertTrue(decomposed.searchOptimizedQuery.contains("Python"))
    }
}
