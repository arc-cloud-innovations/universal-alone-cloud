package com.alone.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskClassifierTest {

    @Test
    fun testClassifyGreetingChat() {
        assertEquals(TaskCategory.CHAT, TaskClassifier.classify("Hello ALONE!"))
        assertEquals(TaskCategory.CHAT, TaskClassifier.classify("How are you today?"))
    }

    @Test
    fun testClassifyQuestion() {
        assertEquals(TaskCategory.QUESTION, TaskClassifier.classify("What is quantum computing?"))
        assertEquals(TaskCategory.QUESTION, TaskClassifier.classify("Can you explain Docker simply?"))
    }

    @Test
    fun testClassifyCoding() {
        assertEquals(TaskCategory.CODING, TaskClassifier.classify("Write a python script to parse JSON"))
        assertEquals(TaskCategory.CODING, TaskClassifier.classify("Debug this Kotlin coroutine function"))
    }

    @Test
    fun testClassifyReasoning() {
        assertEquals(TaskCategory.REASONING, TaskClassifier.classify("Compare the difference between SQL and NoSQL"))
        assertEquals(TaskCategory.REASONING, TaskClassifier.classify("Evaluate the tradeoffs step by step"))
    }

    @Test
    fun testClassifyAppAction() {
        assertEquals(TaskCategory.APP_ACTION, TaskClassifier.classify("Open YouTube"))
        assertEquals(TaskCategory.APP_ACTION, TaskClassifier.classify("Launch WhatsApp"))
    }

    @Test
    fun testClassifySearch() {
        assertEquals(TaskCategory.SEARCH, TaskClassifier.classify("Search for Telugu movies"))
    }

    @Test
    fun testClassifyDeviceAction() {
        assertEquals(TaskCategory.DEVICE_ACTION, TaskClassifier.classify("What is my battery level?"))
        assertEquals(TaskCategory.DEVICE_ACTION, TaskClassifier.classify("Turn on flashlight"))
    }

    @Test
    fun testClassifyAgentTask() {
        assertEquals(TaskCategory.AGENT_TASK, TaskClassifier.classify("Open YouTube and search for Telugu songs"))
        assertEquals(TaskCategory.AGENT_TASK, TaskClassifier.classify("Research latest android accessibility APIs and compare them"))
    }

    @Test
    fun testClassifyClarification() {
        assertEquals(TaskCategory.CLARIFICATION, TaskClassifier.classify("it"))
        assertEquals(TaskCategory.CLARIFICATION, TaskClassifier.classify("open it"))
    }

    @Test
    fun testClassifyTeluguQueries() {
        assertEquals(TaskCategory.QUESTION, TaskClassifier.classify("API అంటే ఏమిటి?"))
        assertEquals(TaskCategory.APP_ACTION, TaskClassifier.classify("యూట్యూబ్ ఓపెన్ చేయండి"))
    }
}
