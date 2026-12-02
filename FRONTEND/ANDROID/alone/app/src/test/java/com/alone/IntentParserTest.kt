package com.alone

import com.alone.brain.IntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntentParserTest {

    @Test
    fun testOpenYouTubeIntent() {
        val intent = IntentParser.fallbackParse("Open YouTube")
        assertEquals("OPEN_APPLICATION", intent.intent)
        assertEquals("YouTube", intent.target)
    }

    @Test
    fun testDirectAppNameIntent() {
        val intent = IntentParser.fallbackParse("YouTube")
        assertEquals("OPEN_APPLICATION", intent.intent)
        assertEquals("YouTube", intent.target)
    }

    @Test
    fun testOpenChromeIntent() {
        val intent = IntentParser.fallbackParse("Open Chrome")
        assertEquals("OPEN_APPLICATION", intent.intent)
        assertEquals("Chrome", intent.target)
    }

    @Test
    fun testSystemInfoIntent() {
        val intent1 = IntentParser.fallbackParse("What phone am I using?")
        assertEquals("SYSTEM_INFO", intent1.intent)

        // Exact query test from user
        val intent2 = IntentParser.fallbackParse("What phone iam using")
        assertEquals("SYSTEM_INFO", intent2.intent)

        val intent3 = IntentParser.fallbackParse("Which phone is this")
        assertEquals("SYSTEM_INFO", intent3.intent)
    }

    @Test
    fun testBatteryInfoIntent() {
        val intent = IntentParser.fallbackParse("What is my battery")
        assertEquals("DEVICE_CONTROL", intent.intent)
        assertEquals("BatteryInfoTool", intent.target)
    }

    @Test
    fun testFlashlightIntent() {
        val intentOn = IntentParser.fallbackParse("Turn on flashlight")
        assertEquals("DEVICE_CONTROL", intentOn.intent)
        assertEquals("FlashlightTool", intentOn.target)
        assertEquals("TURN_ON", intentOn.parameters["action"])

        val intentOff = IntentParser.fallbackParse("Turn off flashlight")
        assertEquals("DEVICE_CONTROL", intentOff.intent)
        assertEquals("FlashlightTool", intentOff.target)
        assertEquals("TURN_OFF", intentOff.parameters["action"])
    }

    @Test
    fun testWiFiControlIntents() {
        val on = IntentParser.fallbackParse("Turn on Wi-Fi")
        assertEquals("DEVICE_CONTROL", on.intent)
        assertEquals("WiFiTool", on.target)
        assertEquals("TURN_ON", on.parameters["action"])

        val onTheWifi = IntentParser.fallbackParse("on the wifi")
        assertEquals("DEVICE_CONTROL", onTheWifi.intent)
        assertEquals("WiFiTool", onTheWifi.target)
        assertEquals("TURN_ON", onTheWifi.parameters["action"])

        val off = IntentParser.fallbackParse("Turn off wifi")
        assertEquals("DEVICE_CONTROL", off.intent)
        assertEquals("WiFiTool", off.target)
        assertEquals("TURN_OFF", off.parameters["action"])

        val settings = IntentParser.fallbackParse("Open Wi-Fi settings")
        assertEquals("DEVICE_CONTROL", settings.intent)
        assertEquals("WiFiTool", settings.target)
        assertEquals("OPEN_SETTINGS", settings.parameters["action"])

        val settingsOfWifi = IntentParser.fallbackParse("open settings of the wifi")
        assertEquals("DEVICE_CONTROL", settingsOfWifi.intent)
        assertEquals("WiFiTool", settingsOfWifi.target)
        assertEquals("OPEN_SETTINGS", settingsOfWifi.parameters["action"])
    }

    @Test
    fun testBluetoothControlIntents() {
        val on = IntentParser.fallbackParse("Turn Bluetooth on")
        assertEquals("DEVICE_CONTROL", on.intent)
        assertEquals("BluetoothTool", on.target)
        assertEquals("TURN_ON", on.parameters["action"])

        val onTheBluetooth = IntentParser.fallbackParse("on the bluetooth")
        assertEquals("DEVICE_CONTROL", onTheBluetooth.intent)
        assertEquals("BluetoothTool", onTheBluetooth.target)
        assertEquals("TURN_ON", onTheBluetooth.parameters["action"])

        val off = IntentParser.fallbackParse("Turn off bluetooth")
        assertEquals("DEVICE_CONTROL", off.intent)
        assertEquals("BluetoothTool", off.target)
        assertEquals("TURN_OFF", off.parameters["action"])

        val settings = IntentParser.fallbackParse("open bluetooth settings")
        assertEquals("DEVICE_CONTROL", settings.intent)
        assertEquals("BluetoothTool", settings.target)
        assertEquals("OPEN_SETTINGS", settings.parameters["action"])

        val settingsOfBt = IntentParser.fallbackParse("open settings of the bluetooth")
        assertEquals("DEVICE_CONTROL", settingsOfBt.intent)
        assertEquals("BluetoothTool", settingsOfBt.target)
        assertEquals("OPEN_SETTINGS", settingsOfBt.parameters["action"])
    }

    @Test
    fun testBrightnessAndVolumeIntents() {
        val bright = IntentParser.fallbackParse("Set brightness to 50 percent")
        assertEquals("DEVICE_CONTROL", bright.intent)
        assertEquals("BrightnessTool", bright.target)
        assertEquals(0.5f, bright.parameters["level"])

        val vol = IntentParser.fallbackParse("Increase volume")
        assertEquals("DEVICE_CONTROL", vol.intent)
        assertEquals("VolumeTool", vol.target)
        assertEquals("INCREASE", vol.parameters["action"])
    }

    @Test
    fun testDoNotDisturbAndRotationIntents() {
        val dnd = IntentParser.fallbackParse("Turn on Do Not Disturb")
        assertEquals("DEVICE_CONTROL", dnd.intent)
        assertEquals("DoNotDisturbTool", dnd.target)
        assertEquals("TURN_ON", dnd.parameters["action"])

        val rotate = IntentParser.fallbackParse("Turn off auto-rotate")
        assertEquals("DEVICE_CONTROL", rotate.intent)
        assertEquals("RotationTool", rotate.target)
        assertEquals("TURN_OFF", rotate.parameters["action"])
    }

    @Test
    fun testAssistantInfoIntent() {
        val intent = IntentParser.fallbackParse("Who are you")
        assertEquals("ASSISTANT_INFO", intent.intent)
    }

    @Test
    fun testLiveScreenCapabilitiesIntents() {
        val intent1 = IntentParser.fallbackParse("What can I do here?")
        assertEquals("SCREEN_CAPABILITIES", intent1.intent)
        assertEquals("current", intent1.target)

        val intent2 = IntentParser.fallbackParse("What can I do on this screen")
        assertEquals("SCREEN_CAPABILITIES", intent2.intent)

        val intent3 = IntentParser.fallbackParse("What are the options here")
        assertEquals("SCREEN_CAPABILITIES", intent3.intent)

        val intent4 = IntentParser.fallbackParse("Control this screen")
        assertEquals("SCREEN_CAPABILITIES", intent4.intent)
    }

    @Test
    fun testLiveScreenReadIntents() {
        val intent1 = IntentParser.fallbackParse("Read this screen")
        assertEquals("SCREEN_READ", intent1.intent)

        val intent2 = IntentParser.fallbackParse("What is on my screen")
        assertEquals("SCREEN_READ", intent2.intent)

        val intent3 = IntentParser.fallbackParse("Read this page")
        assertEquals("SCREEN_READ", intent3.intent)
    }

    @Test
    fun testLiveScreenControlActionIntents() {
        // Click
        val clickIntent = IntentParser.fallbackParse("Click Search")
        assertEquals("SCREEN_CONTROL", clickIntent.intent)
        assertEquals("search", clickIntent.target)
        assertEquals("CLICK", clickIntent.parameters["action"])

        val tapIntent = IntentParser.fallbackParse("Tap the New Note button")
        assertEquals("SCREEN_CONTROL", tapIntent.intent)
        assertEquals("new note button", tapIntent.target)
        assertEquals("CLICK", tapIntent.parameters["action"])

        val openThatIntent = IntentParser.fallbackParse("Open that")
        assertEquals("SCREEN_CONTROL", openThatIntent.intent)
        assertEquals("CLICK", openThatIntent.parameters["action"])

        // Type
        val typeWithField = IntentParser.fallbackParse("Type Introduction to AI into title")
        assertEquals("SCREEN_CONTROL", typeWithField.intent)
        assertEquals("title", typeWithField.target)
        assertEquals("TYPE", typeWithField.parameters["action"])
        assertEquals("introduction to ai", typeWithField.parameters["text"])

        val typeDirect = IntentParser.fallbackParse("Type Hello World")
        assertEquals("SCREEN_CONTROL", typeDirect.intent)
        assertNull(typeDirect.target)
        assertEquals("TYPE", typeDirect.parameters["action"])
        assertEquals("hello world", typeDirect.parameters["text"])

        // Clear text
        val clearIntent = IntentParser.fallbackParse("Clear text")
        assertEquals("SCREEN_CONTROL", clearIntent.intent)
        assertEquals("CLEAR_TEXT", clearIntent.parameters["action"])

        // Toggle in-app
        val toggleOn = IntentParser.fallbackParse("Turn this on")
        assertEquals("SCREEN_CONTROL", toggleOn.intent)
        assertEquals("TOGGLE", toggleOn.parameters["action"])
        assertEquals("ON", toggleOn.parameters["state"])

        val toggleCustom = IntentParser.fallbackParse("Turn on dark mode")
        assertEquals("SCREEN_CONTROL", toggleCustom.intent)
        assertEquals("dark mode", toggleCustom.target)
        assertEquals("TOGGLE", toggleCustom.parameters["action"])
        assertEquals("ON", toggleCustom.parameters["state"])

        // Find on screen
        val findIntent = IntentParser.fallbackParse("Find the notification settings")
        assertEquals("SCREEN_CONTROL", findIntent.intent)
        assertEquals("notification", findIntent.target)
        assertEquals("FIND", findIntent.parameters["action"])

        // Contextual create note
        val noteIntent = IntentParser.fallbackParse("Create a note here")
        assertEquals("SCREEN_CONTROL", noteIntent.intent)
        assertEquals("new note", noteIntent.target)
        assertEquals("CLICK", noteIntent.parameters["action"])
    }

    @Test
    fun testWhatsAppTaskVsQuestionIntents() {
        // Tasks: Open WhatsApp
        val task1 = IntentParser.fallbackParse("open WhatsApp")
        assertEquals("OPEN_APPLICATION", task1.intent)
        assertEquals("WhatsApp", task1.target)

        val task2 = IntentParser.fallbackParse("can you open WhatsApp")
        assertEquals("OPEN_APPLICATION", task2.intent)
        assertEquals("WhatsApp", task2.target)

        val task3 = IntentParser.fallbackParse("please open WhatsApp")
        assertEquals("OPEN_APPLICATION", task3.intent)
        assertEquals("WhatsApp", task3.target)

        val task4 = IntentParser.fallbackParse("launch WhatsApp")
        assertEquals("OPEN_APPLICATION", task4.intent)
        assertEquals("WhatsApp", task4.target)

        val task5 = IntentParser.fallbackParse("WhatsApp")
        assertEquals("OPEN_APPLICATION", task5.intent)
        assertEquals("WhatsApp", task5.target)

        // Informational Questions about WhatsApp
        val q1 = IntentParser.fallbackParse("what is WhatsApp")
        assertEquals("ANSWER_QUESTION", q1.intent)
        assertEquals("WhatsApp", q1.target)

        val q2 = IntentParser.fallbackParse("who made WhatsApp")
        assertEquals("ANSWER_QUESTION", q2.intent)
        assertEquals("WhatsApp", q2.target)

        val q3 = IntentParser.fallbackParse("tell me about WhatsApp")
        assertEquals("ANSWER_QUESTION", q3.intent)
        assertEquals("WhatsApp", q3.target)

        val q4 = IntentParser.fallbackParse("how does WhatsApp work")
        assertEquals("ANSWER_QUESTION", q4.intent)
        assertEquals("WhatsApp", q4.target)
    }

    @Test
    fun testUnknownCommandIntent() {
        val intent = IntentParser.fallbackParse("Do something impossible and explode")
        assertEquals("UNKNOWN", intent.intent)
        assertNull(intent.target)
    }
}
