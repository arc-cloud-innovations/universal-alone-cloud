package com.alone.files

import com.alone.actions.ActionRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AloneFileManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var testDir: File

    @Before
    fun setup() {
        testDir = tempFolder.newFolder("ALONE_TEST")
    }

    @Test
    fun testFolderCreation() {
        val subDir = File(testDir, "Images")
        val created = subDir.mkdirs()
        assertTrue(created)
        assertTrue(subDir.exists())
        assertTrue(subDir.isDirectory)
    }

    @Test
    fun testSaveTextFileAndRead() {
        val file = File(testDir, "test_notes.txt")
        val testContent = "Hello from ALONE Assistant Storage Test"
        file.writeText(testContent, Charsets.UTF_8)

        assertTrue(file.exists())
        assertEquals(testContent, file.readText(Charsets.UTF_8))
    }

    @Test
    fun testSaveNestedFile() {
        val folder = File(testDir, "Vault")
        folder.mkdirs()
        val file = File(folder, "data.json")
        val json = "{\"status\": \"ready\", \"storage\": true}"
        file.writeText(json, Charsets.UTF_8)

        assertTrue(file.exists())
        assertEquals(json, file.readText())
    }

    @Test
    fun testActionRegistryContainsStorageActions() {
        val registry = ActionRegistry()
        assertTrue(registry.isRegistered("CREATE_FOLDER"))
        assertTrue(registry.isRegistered("SAVE_FILE"))
        assertTrue(registry.isRegistered("SAVE_IMAGE"))
        assertTrue(registry.isRegistered("LIST_STORAGE_FILES"))
        assertTrue(registry.isRegistered("READ_FILE"))
        assertTrue(registry.isRegistered("ALONE_SETTINGS"))
    }

    @Test
    fun testFileCreationVoiceCommandParsing() {
        val intent1 = com.alone.brain.IntentParser.fallbackParse("create file in my Downloads folder")
        assertEquals("SAVE_FILE", intent1.intent)
        assertEquals("Downloads", intent1.parameters["folder"])

        val intent2 = com.alone.brain.IntentParser.fallbackParse("create a file called notes.txt in my Downloads folder")
        assertEquals("SAVE_FILE", intent2.intent)
        assertEquals("notes.txt", intent2.target)
        assertEquals("Downloads", intent2.parameters["folder"])

        val intent3 = com.alone.brain.IntentParser.fallbackParse("create folder ProjectX in Downloads")
        assertEquals("CREATE_FOLDER", intent3.intent)
        assertEquals("ProjectX", intent3.target)
        assertEquals("Downloads", intent3.parameters["parent"])

        val intent4 = com.alone.brain.IntentParser.fallbackParse("read the file manager in my mobile")
        assertEquals("LIST_STORAGE_FILES", intent4.intent)
        assertEquals("mobile", intent4.parameters["folder"])

        val intent5 = com.alone.brain.IntentParser.fallbackParse("list files in my Downloads folder")
        assertEquals("LIST_STORAGE_FILES", intent5.intent)
        assertEquals("Downloads", intent5.parameters["folder"])

        val intent6 = com.alone.brain.IntentParser.fallbackParse("read file note.txt in downloads")
        assertEquals("READ_FILE", intent6.intent)
        assertEquals("note.txt", intent6.target)
        assertEquals("Downloads", intent6.parameters["folder"])
    }

    @Test
    fun testAloneSettingsVoiceCommandParsing() {
        val intent1 = com.alone.brain.IntentParser.fallbackParse("alone settings")
        assertEquals("ALONE_SETTINGS", intent1.intent)
        assertEquals("OPEN_SETTINGS", intent1.target)

        val intent2 = com.alone.brain.IntentParser.fallbackParse("open settings of alone")
        assertEquals("ALONE_SETTINGS", intent2.intent)
        assertEquals("OPEN_SETTINGS", intent2.target)

        val intent3 = com.alone.brain.IntentParser.fallbackParse("turn off wake word")
        assertEquals("ALONE_SETTINGS", intent3.intent)
        assertEquals("DISABLE_WAKE_WORD", intent3.target)

        val intent4 = com.alone.brain.IntentParser.fallbackParse("turn on wake word")
        assertEquals("ALONE_SETTINGS", intent4.intent)
        assertEquals("ENABLE_WAKE_WORD", intent4.target)

        val intent5 = com.alone.brain.IntentParser.fallbackParse("check permissions")
        assertEquals("ALONE_SETTINGS", intent5.intent)
        assertEquals("CHECK_PERMISSIONS", intent5.target)
    }
}
