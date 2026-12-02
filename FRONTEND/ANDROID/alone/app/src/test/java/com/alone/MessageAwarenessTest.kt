package com.alone

import com.alone.notifications.classifier.MessageApplicationClassifier
import com.alone.notifications.classifier.NotificationDuplicateFilter
import com.alone.notifications.engine.InterruptionDecision
import com.alone.notifications.engine.MessageAnnouncementFormatter
import com.alone.notifications.engine.MessageAwarenessDebugTracker
import com.alone.notifications.model.AloneMessageEvent
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit test suite for ALONE Background Message Awareness.
 *
 * Verifies:
 * - Application classification and package recognition
 * - Duplicate notification and repost suppression
 * - Natural assistant speech template formatting
 * - Privacy-first defaults (content never leaked by default)
 * - Lock-screen privacy behavior
 * - Multi-message aggregation and burst handling
 * - Diagnostic debug event tracking
 */
class MessageAwarenessTest {

    // ─── 1. Package Classification & Supported Apps ───────────────────────────

    @Test
    fun testSupportedMessagingPackagesAreConfigured() {
        val smsPackages = MessageApplicationClassifier.DEFAULT_SMS_PACKAGES
        assertTrue(smsPackages.contains("com.google.android.apps.messaging"))
        assertTrue(smsPackages.contains("com.samsung.android.messaging"))

        val chatPackages = MessageApplicationClassifier.SUPPORTED_MESSAGING_PACKAGES
        assertTrue(chatPackages.contains("com.whatsapp"))
        assertTrue(chatPackages.contains("org.telegram.messenger"))
        assertTrue(chatPackages.contains("org.thoughtcrime.securesms"))
        assertTrue(chatPackages.contains("com.discord"))
        assertTrue(chatPackages.contains("com.Slack"))
    }

    // ─── 2. Duplicate Notification Protection Tests ───────────────────────────

    @Test
    fun testDuplicateFilterSuppressesIdenticalReposts() {
        val filter = NotificationDuplicateFilter(maxCacheSize = 10, expiryDurationMs = 60000L)
        val event = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Rahul",
            title = "Rahul",
            messagePreview = "Hello there",
            timestamp = System.currentTimeMillis(),
            notificationKey = "wa_key_1"
        )

        // First post is NEW
        val isFirstDuplicate = filter.isDuplicate(event)
        assertFalse("First notification must not be duplicate", isFirstDuplicate)

        // Second post with identical content is DUPLICATE
        val isSecondDuplicate = filter.isDuplicate(event)
        assertTrue("Subsequent repost with identical content must be duplicate", isSecondDuplicate)

        // Post with new content in same conversation is NOT duplicate
        val updatedEvent = event.copy(messagePreview = "Where are you?")
        assertFalse("New content in same conversation must NOT be duplicate", filter.isDuplicate(updatedEvent))

        // Notification removal from system tray removes from cache
        filter.onNotificationRemoved("wa_key_1")
        assertFalse("Removed key should allow new post", filter.isDuplicate(event))
    }

    // ─── 3. Privacy-First Natural Announcement Formatting ─────────────────────

    @Test
    fun testSingleMessageSpeechFormattingPrivacyFirst() {
        val event = AloneMessageEvent(
            packageName = "com.google.android.apps.messaging",
            applicationName = "Messages",
            senderName = "Rahul",
            title = "Rahul",
            messagePreview = "Confidential OTP 492049",
            timestamp = System.currentTimeMillis(),
            notificationKey = "key_1"
        )

        // Privacy-first default: speakSenderName = true, speakContent = false
        val announcement = MessageAnnouncementFormatter.formatSingleMessage(
            event = event,
            speakSenderName = true,
            speakContent = false
        )

        assertEquals("Sir, you have a new message from Rahul.", announcement)
        assertFalse("Default announcement must NOT leak private message content", announcement.contains("492049"))
        assertFalse("Default announcement must NOT leak private message content", announcement.contains("Confidential"))
    }

    @Test
    fun testSingleMessageSpeechFormattingWithContentExplicitlyAllowed() {
        val event = AloneMessageEvent(
            packageName = "com.google.android.apps.messaging",
            applicationName = "Messages",
            senderName = "Rahul",
            title = "Rahul",
            messagePreview = "Are you coming?",
            timestamp = System.currentTimeMillis(),
            notificationKey = "key_1"
        )

        val announcement = MessageAnnouncementFormatter.formatSingleMessage(
            event = event,
            speakSenderName = true,
            speakContent = true // User explicitly enabled content reading
        )

        assertTrue(announcement.contains("Are you coming?"))
        assertTrue(announcement.contains("Rahul"))
    }

    @Test
    fun testTeluguNotificationFormattingAndUnicodePreservation() {
        val teluguEvent = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "రాహుల్",
            title = "రాహుల్",
            messagePreview = "నమస్కారం! మీరు ఎలా ఉన్నారు? రేపు కలుద్దాం.",
            timestamp = System.currentTimeMillis(),
            notificationKey = "wa_te_1"
        )

        val announcement = MessageAnnouncementFormatter.formatSingleMessage(
            event = teluguEvent,
            speakSenderName = true,
            speakContent = true
        )

        // Verifies announcement is formatted in proper natural Telugu
        assertTrue("Must start with Telugu greeting", announcement.startsWith("సర్, మీకు WhatsApp లో రాహుల్ నుండి కొత్త మెసేజ్ వచ్చింది:"))
        assertTrue("Must preserve Telugu content with vowel signs", announcement.contains("నమస్కారం! మీరు ఎలా ఉన్నారు? రేపు కలుద్దాం."))

        // Verify cleanContentText preserves Telugu combining marks \p{M}
        val cleanContent = MessageAnnouncementFormatter.cleanContentText("నమస్కారం! మీరు బాగున్నారా?")
        assertEquals("నమస్కారం! మీరు బాగున్నారా?", cleanContent)

        // Verify cleanNameText preserves Telugu virama and vowel marks
        val cleanSender = MessageAnnouncementFormatter.cleanNameText("శ్రీను")
        assertEquals("శ్రీను", cleanSender)
    }

    @Test
    fun testTeluguMultipleMessagesFormatting() {
        val event1 = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "రాహుల్",
            title = "రాహుల్",
            messagePreview = "ఎలా ఉన్నారు?",
            timestamp = System.currentTimeMillis(),
            notificationKey = "k_te_1"
        )
        val event2 = event1.copy(messagePreview = "రేపు రండి", notificationKey = "k_te_2")

        val multipleAnnouncement = MessageAnnouncementFormatter.formatMultipleMessages(
            listOf(event1, event2),
            speakSenderName = true
        )

        assertEquals("సర్, మీకు WhatsApp లో రాహుల్ నుండి కొత్త మెసేజ్‌లు వచ్చాయి.", multipleAnnouncement)
    }

    @Test
    fun testSingleMessageSpeechFormattingWithAppFallback() {
        val event = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Alice",
            title = "Alice",
            messagePreview = "See you soon",
            timestamp = System.currentTimeMillis(),
            notificationKey = "key_wa"
        )

        val announcement = MessageAnnouncementFormatter.formatSingleMessage(
            event = event,
            speakSenderName = true,
            speakContent = false
        )

        assertEquals("Sir, you have a new message from Alice on WhatsApp.", announcement)
    }

    @Test
    fun testMultipleMessagesAggregatedAnnouncement() {
        val event1 = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Rahul",
            title = "Rahul",
            messagePreview = "Msg 1",
            timestamp = System.currentTimeMillis(),
            notificationKey = "k1"
        )
        val event2 = event1.copy(messagePreview = "Msg 2", notificationKey = "k2")
        val event3 = event1.copy(messagePreview = "Msg 3", notificationKey = "k3")

        // Messages from same sender without speaking numbers
        val sameSenderAnnouncement = MessageAnnouncementFormatter.formatMultipleMessages(
            listOf(event1, event2, event3),
            speakSenderName = true
        )
        assertEquals("Sir, you have new messages from Rahul on WhatsApp.", sameSenderAnnouncement)
        assertFalse("Must not speak numbers", sameSenderAnnouncement.any { it.isDigit() })

        // Messages from different senders without speaking numbers
        val event4 = event1.copy(senderName = "Priya", notificationKey = "k4")
        val mixedSenderAnnouncement = MessageAnnouncementFormatter.formatMultipleMessages(
            listOf(event1, event4),
            speakSenderName = true
        )
        assertEquals("Sir, you have new messages from Rahul and Priya on WhatsApp.", mixedSenderAnnouncement)
        assertFalse("Must not speak numbers", mixedSenderAnnouncement.any { it.isDigit() })

        // Multiple senders without sender naming
        val genericMultipleAnnouncement = MessageAnnouncementFormatter.formatMultipleMessages(
            listOf(event1, event4),
            speakSenderName = false
        )
        assertEquals("Sir, you have new messages on WhatsApp.", genericMultipleAnnouncement)
        assertFalse("Must not speak numbers", genericMultipleAnnouncement.any { it.isDigit() })
    }

    @Test
    fun testNotificationStripsSymbolsAndNumbersFromSenderAndContent() {
        // Sender with phone number digits and symbols
        val phoneEvent = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "+91 98765-43210",
            title = "+91 98765-43210",
            messagePreview = "Order #1234 is confirmed! Total $50...",
            timestamp = System.currentTimeMillis(),
            notificationKey = "wa_phone"
        )

        val phoneAnnouncement = MessageAnnouncementFormatter.formatSingleMessage(
            event = phoneEvent,
            speakSenderName = true,
            speakContent = false
        )

        // Must NOT speak the phone number digits or symbols; falls back cleanly to app name
        assertEquals("Sir, you have a new message on WhatsApp.", phoneAnnouncement)
        assertFalse("Must not contain digits", phoneAnnouncement.any { it.isDigit() })

        // Sender with emojis, symbols, and numbers
        val emojiEvent = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "🔥 Satya Nadella #1 🚀",
            title = "🔥 Satya Nadella #1 🚀",
            messagePreview = "Hello team @microsoft 2026!",
            timestamp = System.currentTimeMillis(),
            notificationKey = "wa_emoji"
        )

        val emojiAnnouncement = MessageAnnouncementFormatter.formatSingleMessage(
            event = emojiEvent,
            speakSenderName = true,
            speakContent = false
        )

        assertEquals("Sir, you have a new message from Satya Nadella on WhatsApp.", emojiAnnouncement)
        assertFalse("Must not contain digits", emojiAnnouncement.any { it.isDigit() })
        assertFalse("Must not contain #", emojiAnnouncement.contains("#"))
        assertFalse("Must not contain emojis", emojiAnnouncement.contains("🔥"))

        // When content is spoken, digits and symbols are stripped
        val contentAnnouncement = MessageAnnouncementFormatter.formatSingleMessage(
            event = emojiEvent,
            speakSenderName = true,
            speakContent = true
        )
        assertTrue(contentAnnouncement.contains("Satya Nadella"))
        assertFalse("Must not contain digits in content", contentAnnouncement.any { it.isDigit() })
        assertFalse("Must not contain @ symbol in content", contentAnnouncement.contains("@"))
    }

    // ─── 4. Lock Screen Privacy Tests ──────────────────────────────────────────

    @Test
    fun testLockScreenPrivacyProtection() {
        val event = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Secret Contact",
            title = "Secret Contact",
            messagePreview = "Top Secret 12345",
            timestamp = System.currentTimeMillis(),
            notificationKey = "key_lock"
        )

        // Device locked: lockScreenBehavior = "SENDER_ONLY", user enabled speakContent = true
        val announcement = MessageAnnouncementFormatter.formatSingleMessage(
            event = event,
            speakSenderName = true,
            speakContent = true, // User enabled it, but screen is locked!
            isDeviceLocked = true,
            lockScreenBehavior = "SENDER_ONLY"
        )

        assertEquals("Sir, you have a new message from Secret Contact on WhatsApp.", announcement)
        assertFalse("Must NOT read message content on locked device under SENDER_ONLY rule", announcement.contains("Top Secret"))
    }

    // ─── 5. Message Event Model Sanitization ───────────────────────────────────

    @Test
    fun testAloneMessageEventSanitizedLogDoesNotLeakBody() {
        val event = AloneMessageEvent(
            packageName = "com.google.android.apps.messaging",
            applicationName = "Messages",
            senderName = "Bank",
            title = "Bank OTP",
            messagePreview = "Your secret code is 881290",
            timestamp = 1700000000000L,
            notificationKey = "bank_key"
        )

        val sanitized = event.toSanitizedLog()
        assertTrue(sanitized.contains("pkg=com.google.android.apps.messaging"))
        assertTrue(sanitized.contains("hasPreview=true"))
        assertFalse("Sanitized log must NEVER expose the private message preview", sanitized.contains("881290"))
        assertFalse("Sanitized log must NEVER expose the private message preview", sanitized.contains("secret code"))
    }

    // ─── 6. Debug Diagnostic State Tracking ────────────────────────────────────

    @Test
    fun testMessageAwarenessDebugTrackerMasksSender() {
        MessageAwarenessDebugTracker.recordEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            sender = "Rahul",
            wasProcessed = true,
            wasActivated = true,
            statusOrReason = "Activated",
            announcement = "Sir, you have a new message from Rahul on WhatsApp."
        )

        val debug = MessageAwarenessDebugTracker.debugInfo.value
        assertEquals("com.whatsapp", debug.packageName)
        assertEquals("WhatsApp", debug.applicationName)
        assertEquals("R***l", debug.senderMasked) // Masked for privacy
        assertTrue(debug.wasProcessed)
        assertTrue(debug.wasActivated)
    }

    // ─── 7. Interruption Decision Sealed Hierarchy ─────────────────────────────

    @Test
    fun testInterruptionDecisionHierarchy() {
        val allow = InterruptionDecision.Allow
        val queue = InterruptionDecision.QueueForLater
        val suppress = InterruptionDecision.Suppress("Call in progress")

        assertTrue(allow is InterruptionDecision)
        assertTrue(queue is InterruptionDecision)
        assertTrue(suppress is InterruptionDecision)
        assertEquals("Call in progress", suppress.reason)
    }

    // ─── 8. Non-Disturbing Liquid Wave Overlay Verification ───────────────────

    @Test
    fun testNonDisturbingWaveOverlayAvailable() {
        assertFalse("Overlay should not be showing initially", com.alone.assistant.AloneNonDisturbingWaveOverlay.isShowing())
    }

    // ─── 9. Emergency-Only Notification Filter Tests ──────────────────────────

    @Test
    fun testEmergencyOnlyNotificationClassification() {
        // Routine message should NOT be classified as emergency
        val routineMsg = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Rahul",
            title = "Rahul",
            messagePreview = "Hey, did you watch the cricket match yesterday?",
            timestamp = System.currentTimeMillis(),
            notificationKey = "notif_routine_1"
        )
        assertFalse(
            "Routine chat message must not be classified as emergency",
            com.alone.notifications.engine.AloneMessageEventProcessor.isEmergencyNotification(routineMsg)
        )

        // OTP verification alert must be classified as emergency
        val otpMsg = AloneMessageEvent(
            packageName = "com.google.android.apps.messaging",
            applicationName = "Messages",
            senderName = "Bank",
            title = "SBI Alert",
            messagePreview = "Your OTP verification code is 482910 for transaction.",
            timestamp = System.currentTimeMillis(),
            notificationKey = "notif_otp_1"
        )
        assertTrue(
            "OTP verification alert must be classified as emergency",
            com.alone.notifications.engine.AloneMessageEventProcessor.isEmergencyNotification(otpMsg)
        )

        // SOS / hospital emergency alert in English
        val urgentSosMsg = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Mom",
            title = "Mom",
            messagePreview = "Emergency! Please come to hospital immediately!",
            timestamp = System.currentTimeMillis(),
            notificationKey = "notif_sos_1"
        )
        assertTrue(
            "Urgent SOS/hospital alert must be classified as emergency",
            com.alone.notifications.engine.AloneMessageEventProcessor.isEmergencyNotification(urgentSosMsg)
        )

        // Telugu emergency alert
        val teluguEmergencyMsg = AloneMessageEvent(
            packageName = "com.whatsapp",
            applicationName = "WhatsApp",
            senderName = "Friend",
            title = "Friend",
            messagePreview = "అత్యవసరం! వెంటనే కాల్ చేయి",
            timestamp = System.currentTimeMillis(),
            notificationKey = "notif_te_sos_1"
        )
        assertTrue(
            "Telugu emergency notification must be classified as emergency",
            com.alone.notifications.engine.AloneMessageEventProcessor.isEmergencyNotification(teluguEmergencyMsg)
        )
    }
}
