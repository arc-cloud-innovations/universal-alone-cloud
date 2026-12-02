package com.alone.tools.providers

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FileSearchProvider(private val context: Context) {

    companion object {
        private const val TAG = "FileSearchProvider"
    }

    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ media permissions (READ_MEDIA_IMAGES, etc.) or standard storage read
            true
        } else {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun searchFiles(query: String, maxResults: Int = 5): AssistantResult {
        val cleanQuery = query.trim()
        val items = mutableListOf<ResultItem>()

        try {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.SIZE
            )

            // Search query filter
            val selection = if (cleanQuery.isNotBlank()) {
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            } else null

            val selectionArgs = if (cleanQuery.isNotBlank()) {
                arrayOf("%$cleanQuery%")
            } else null

            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            val queryUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Files.getContentUri("external")
            }

            val cursor: Cursor? = context.contentResolver.query(
                queryUri,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)

                while (c.moveToNext() && items.size < maxResults) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "Unnamed File"
                    val mime = c.getString(mimeCol) ?: ""
                    val modSeconds = c.getLong(modCol)
                    val sizeBytes = c.getLong(sizeCol)

                    val fileUri = ContentUris.withAppendedId(queryUri, id).toString()
                    val iconType = deduceIconType(name, mime)
                    val formattedDate = formatModifiedDate(modSeconds * 1000L)
                    val formattedSize = formatFileSize(sizeBytes)

                    items.add(
                        ResultItem(
                            id = id.toString(),
                            title = name,
                            subtitle = "Modified $formattedDate · $formattedSize",
                            details = mime,
                            iconType = iconType,
                            timestamp = modSeconds * 1000L,
                            actionPayload = fileUri,
                            uri = fileUri
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Storage permission required: ${e.message}")
            return AssistantResult(
                type = ResultType.ERROR,
                title = "Permission Required",
                summary = "To search your files, ALONE needs storage access permission.",
                voiceExplanation = "To search your files, ALONE needs permission to access storage.",
                source = "Files",
                isSuccess = false
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error querying files: ${e.message}", e)
        }

        if (items.isEmpty()) {
            return AssistantResult(
                type = ResultType.FILE,
                title = "Files",
                summary = "No files found matching \"$query\".",
                voiceExplanation = "I couldn't find any files matching $query.",
                source = "Files",
                items = emptyList()
            )
        }

        val countText = if (items.size == 1) "1 file" else "${items.size} files"
        val topFile = items.first()
        val voiceMsg = "I found $countText matching \"$query\". The most recently modified one is ${topFile.title}."

        return AssistantResult(
            type = ResultType.FILE,
            title = "Found $countText",
            summary = "Found $countText matching your query",
            items = items,
            source = "Files",
            actions = listOf(
                ResultAction(id = "OPEN_LATEST", label = "Open", actionType = "OPEN_URI", payload = topFile.uri)
            ),
            voiceExplanation = voiceMsg
        )
    }

    private fun deduceIconType(name: String, mime: String): String {
        val lowerName = name.lowercase()
        return when {
            lowerName.endsWith(".ppt") || lowerName.endsWith(".pptx") || mime.contains("presentation") -> "FILE_PPT"
            lowerName.endsWith(".pdf") || mime.contains("pdf") -> "FILE_PDF"
            lowerName.endsWith(".doc") || lowerName.endsWith(".docx") || mime.contains("word") -> "FILE_DOC"
            lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || mime.contains("sheet") -> "FILE_SHEET"
            lowerName.endsWith(".jpg") || lowerName.endsWith(".png") || lowerName.endsWith(".jpeg") || mime.startsWith("image/") -> "FILE_IMAGE"
            else -> "GENERIC"
        }
    }

    private fun formatModifiedDate(timestampMs: Long): String {
        if (timestampMs <= 0) return "Recently"
        val now = System.currentTimeMillis()
        val diff = now - timestampMs
        val oneDay = 24 * 60 * 60 * 1000L

        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dateFmt = SimpleDateFormat("MMM d", Locale.getDefault())

        return when {
            diff < oneDay -> "today · ${timeFmt.format(Date(timestampMs))}"
            diff < 2 * oneDay -> "yesterday · ${timeFmt.format(Date(timestampMs))}"
            else -> "${dateFmt.format(Date(timestampMs))} · ${timeFmt.format(Date(timestampMs))}"
        }
    }

    private fun formatFileSize(sizeBytes: Long): String {
        if (sizeBytes <= 0) return "0 KB"
        val kb = sizeBytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb)
        }
    }
}
