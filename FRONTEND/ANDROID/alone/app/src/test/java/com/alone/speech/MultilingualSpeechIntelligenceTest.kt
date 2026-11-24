package com.alone.speech

import org.junit.Assert.*
import org.junit.Test

class MultilingualSpeechIntelligenceTest {

    @Test
    fun testA_TeluguDetection() {
        val text = "నమస్కారం సర్, నేను ALONE."
        val result = ResponseLanguageDetector.detectLanguage(text)

        assertEquals("te-IN", result.primaryLanguageTag)
        assertTrue(result.confidence > 0.8f)
        assertFalse(result.requiresUserPreference)
        assertTrue(result.segments.isNotEmpty())
        assertEquals("te-IN", result.segments[0].languageTag)
        // Original Telugu Unicode characters must remain intact
        assertTrue(result.segments[0].text.contains("నమస్కారం"))
    }

    @Test
    fun testB_EnglishDetection() {
        val text = "Hello sir, how can I help you?"
        val result = ResponseLanguageDetector.detectLanguage(text)

        assertEquals("en-IN", result.primaryLanguageTag)
        assertTrue(result.confidence > 0.8f)
        assertEquals(1, result.segments.size)
        assertEquals("en-IN", result.segments[0].languageTag)
    }

    @Test
    fun testC_HindiDetection() {
        val text = "भारत की राजधानी नई दिल्ली है।"
        val result = ResponseLanguageDetector.detectLanguage(text)

        assertEquals("hi-IN", result.primaryLanguageTag)
        assertTrue(result.confidence > 0.8f)
        assertEquals(1, result.segments.size)
        assertEquals("hi-IN", result.segments[0].languageTag)
        assertTrue(result.segments[0].text.contains("भारत"))
    }

    @Test
    fun testD_MixedTeluguAndEnglish() {
        val text = "సర్, Google గురించి మీకు సమాచారం అందిస్తాను."
        val result = ResponseLanguageDetector.detectLanguage(text)

        assertEquals("te-IN", result.primaryLanguageTag)
        assertEquals(1, result.segments.size)
        // Sentence is preserved as single segment in te-IN to prevent voice hopping
        assertEquals("te-IN", result.segments[0].languageTag)
        assertTrue(result.segments[0].isMixedContent)
        // English brand names are intact
        assertTrue(result.segments[0].text.contains("Google"))
        assertTrue(result.segments[0].text.contains("సమాచారం"))
    }

    @Test
    fun testE_MixedEnglishAndTelugu() {
        val text = "Today మనం Artificial Intelligence గురించి నేర్చుకుందాం."
        val result = ResponseLanguageDetector.detectLanguage(text)

        assertEquals("te-IN", result.primaryLanguageTag)
        val segment = result.segments[0]
        assertEquals("te-IN", segment.languageTag)
        assertTrue(segment.isMixedContent)
        assertTrue(segment.text.contains("Artificial Intelligence"))
        assertTrue(segment.text.contains("నేర్చుకుందాం"))
    }

    @Test
    fun testF_NumbersAndTechnicalTerms() {
        val text = "ALONE supports Android 15 and uses AI APIs."
        val preprocessed = SpeechTextPreprocessor.preprocess(text)

        // Pronunciation overrides applied to spoken text
        assertTrue(preprocessed.contains("Alone"))
        assertTrue(preprocessed.contains("Android 15"))
        assertTrue(preprocessed.contains("A I"))
        assertTrue(preprocessed.contains("A P Is"))

        val result = ResponseLanguageDetector.detectLanguage(preprocessed)
        assertEquals("en-IN", result.primaryLanguageTag)
    }

    @Test
    fun testG_TextPreprocessorPreservesTeluguUnicode() {
        val text = "నమస్కారం సర్! **₹500** రీఛార్జ్ విజయవంతమైంది. 100% పూర్తయింది."
        val preprocessed = SpeechTextPreprocessor.preprocess(text)

        // Verifies Telugu vowels, virama, combining marks are completely preserved
        assertTrue(preprocessed.contains("నమస్కారం"))
        assertTrue(preprocessed.contains("విజయవంతమైంది"))
        assertTrue(preprocessed.contains("పూర్తయింది"))
        // Markdown bold stripped, currency & percentage expanded
        assertTrue(preprocessed.contains("500 rupees"))
        assertTrue(preprocessed.contains("100 percent"))
        assertFalse(preprocessed.contains("**"))
        assertFalse(preprocessed.contains("₹"))
    }

    @Test
    fun testH_LongResponseSentenceSplitting() {
        val text = "భారతదేశం విభిన్న సంస్కృతుల దేశం. ఇక్కడ అనేక భాషలు మాట్లాడతారు. ప్రతి రాష్ట్రానికి ప్రత్యేక గుర్తింపు ఉంది."
        val sentences = ResponseLanguageDetector.splitIntoSentences(text)

        assertEquals(3, sentences.size)
        assertEquals("భారతదేశం విభిన్న సంస్కృతుల దేశం.", sentences[0])
        assertEquals("ఇక్కడ అనేక భాషలు మాట్లాడతారు.", sentences[1])
        assertEquals("ప్రతి రాష్ట్రానికి ప్రత్యేక గుర్తింపు ఉంది.", sentences[2])
    }

    @Test
    fun testI_ExplicitUserPreferenceOverridesDetection() {
        val text = "Google CEO Sundar Pichai."
        // User explicitly chose Telugu
        val result = ResponseLanguageDetector.detectLanguage(
            text = text,
            userPreference = "TELUGU"
        )

        assertEquals("te-IN", result.primaryLanguageTag)
        assertEquals("te-IN", result.segments[0].languageTag)
    }

    @Test
    fun testJ_StoneResponseMetadataLanguage() {
        val text = "வணக்கம், நான் ALONE."
        val result = ResponseLanguageDetector.detectLanguage(
            text = text,
            stoneMetadataLanguage = "ta-IN"
        )

        assertEquals("ta-IN", result.primaryLanguageTag)
        assertEquals("ta-IN", result.segments[0].languageTag)
    }

    @Test
    fun testK_MultipleIndianLanguagesScriptRecognition() {
        val tamil = ResponseLanguageDetector.detectLanguage("வணக்கம் சார்")
        assertEquals("ta-IN", tamil.primaryLanguageTag)

        val kannada = ResponseLanguageDetector.detectLanguage("ನಮಸ್ಕಾರ ಸರ್")
        assertEquals("kn-IN", kannada.primaryLanguageTag)

        val malayalam = ResponseLanguageDetector.detectLanguage("നമസ്കാരം സാർ")
        assertEquals("ml-IN", malayalam.primaryLanguageTag)

        val bengali = ResponseLanguageDetector.detectLanguage("নমস্কার স্যার")
        assertEquals("bn-IN", bengali.primaryLanguageTag)

        val gujarati = ResponseLanguageDetector.detectLanguage("નમસ્તે સર")
        assertEquals("gu-IN", gujarati.primaryLanguageTag)

        val punjabi = ResponseLanguageDetector.detectLanguage("ਸਤਿ ਸ੍ਰੀ ਅਕਾਲ ਸਰ")
        assertEquals("pa-IN", punjabi.primaryLanguageTag)

        val urdu = ResponseLanguageDetector.detectLanguage("آداب جناب")
        assertEquals("ur-IN", urdu.primaryLanguageTag)
    }
}
