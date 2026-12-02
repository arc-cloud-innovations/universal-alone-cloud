package com.alone.tools.providers

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class CalendarProvider(private val context: Context) {

    companion object {
        private const val TAG = "CalendarProvider"
    }

    fun hasReadPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasWritePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun queryEvents(titleQuery: String? = null, daysAhead: Int = 7): AssistantResult {
        if (!hasReadPermission()) {
            return AssistantResult(
                type = ResultType.ERROR,
                title = "Permission Required",
                summary = "To view your schedule, ALONE needs calendar access permission.",
                voiceExplanation = "To check your calendar, ALONE needs calendar access permission.",
                source = "Calendar",
                isSuccess = false
            )
        }

        val items = mutableListOf<ResultItem>()
        try {
            val startMillis = System.currentTimeMillis()
            val endMillis = startMillis + (daysAhead * 24 * 60 * 60 * 1000L)

            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.EVENT_LOCATION
            )

            val selection = if (!titleQuery.isNullOrBlank()) {
                "(${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?) AND (${CalendarContract.Events.TITLE} LIKE ?)"
            } else {
                "(${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?)"
            }

            val selectionArgs = if (!titleQuery.isNullOrBlank()) {
                arrayOf(startMillis.toString(), endMillis.toString(), "%$titleQuery%")
            } else {
                arrayOf(startMillis.toString(), endMillis.toString())
            }

            val cursor: Cursor? = context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Events.DTSTART} ASC"
            )

            val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(CalendarContract.Events._ID)
                val titleCol = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                val startCol = c.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                val locCol = c.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)

                while (c.moveToNext() && items.size < 5) {
                    val id = c.getLong(idCol)
                    val title = c.getString(titleCol) ?: "Event"
                    val start = c.getLong(startCol)
                    val loc = c.getString(locCol) ?: ""

                    val whenStr = "${dateFmt.format(Date(start))} at ${timeFmt.format(Date(start))}"

                    items.add(
                        ResultItem(
                            id = id.toString(),
                            title = title,
                            subtitle = whenStr,
                            details = loc.ifBlank { null },
                            iconType = "CALENDAR",
                            timestamp = start
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying calendar: ${e.message}", e)
        }

        if (items.isEmpty()) {
            val label = if (titleQuery.isNullOrBlank()) "upcoming events" else "events matching \"$titleQuery\""
            return AssistantResult(
                type = ResultType.CALENDAR,
                title = "Calendar",
                summary = "No $label found for the next $daysAhead days.",
                voiceExplanation = "You don't have any $label in the next few days.",
                source = "Calendar",
                items = emptyList()
            )
        }

        val top = items.first()
        val voiceMsg = "You have ${items.size} upcoming ${if (items.size == 1) "event" else "events"}. The next one is ${top.title} on ${top.subtitle}."

        return AssistantResult(
            type = ResultType.CALENDAR,
            title = "Upcoming Events",
            summary = "${items.size} upcoming events found",
            items = items,
            source = "Calendar",
            voiceExplanation = voiceMsg
        )
    }

    /**
     * Stages a calendar event for consequential confirmation before inserting.
     */
    fun stageCalendarEvent(
        title: String,
        startTimeMs: Long,
        endTimeMs: Long = startTimeMs + (60 * 60 * 1000L),
        location: String = ""
    ): AssistantResult {
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())

        val dateStr = dateFmt.format(Date(startTimeMs))
        val timeStr = "${timeFmt.format(Date(startTimeMs))} - ${timeFmt.format(Date(endTimeMs))}"

        val item = ResultItem(
            id = "pending_event",
            title = title,
            subtitle = "$dateStr · $timeStr",
            details = location.ifBlank { "No location" },
            iconType = "CALENDAR",
            timestamp = startTimeMs,
            metadata = mapOf(
                "title" to title,
                "startTime" to startTimeMs,
                "endTime" to endTimeMs,
                "location" to location
            )
        )

        val voiceMsg = "I've prepared the event \"$title\" for $dateStr at ${timeFmt.format(Date(startTimeMs))}. Would you like me to add it to your calendar?"

        return AssistantResult(
            type = ResultType.ACTION_CONFIRMATION,
            title = "Schedule Event",
            summary = "Preview: $title",
            content = "$dateStr\n$timeStr",
            items = listOf(item),
            source = "Calendar",
            requiresConfirmation = true,
            actions = listOf(
                ResultAction(id = "CONFIRM", label = "Create Event", actionType = "CONFIRM_ACTION", payload = title),
                ResultAction(id = "CANCEL", label = "Cancel", actionType = "CANCEL_ACTION", payload = title)
            ),
            voiceExplanation = voiceMsg
        )
    }

    /**
     * Executes the actual insertion into CalendarContract after explicit user confirmation.
     */
    fun insertEvent(
        title: String,
        startTimeMs: Long,
        endTimeMs: Long = startTimeMs + (60 * 60 * 1000L),
        location: String = ""
    ): AssistantResult {
        return try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTimeMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTimeMs)
                if (location.isNotBlank()) {
                    putExtra(CalendarContract.Events.EVENT_LOCATION, location)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)

            val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            val dateFmt = SimpleDateFormat("MMMM d", Locale.getDefault())
            val dateStr = "${dateFmt.format(Date(startTimeMs))} at ${timeFmt.format(Date(startTimeMs))}"

            AssistantResult(
                type = ResultType.CALENDAR,
                title = "Event Added",
                summary = "$title scheduled for $dateStr",
                source = "Calendar",
                voiceExplanation = "I have created the event \"$title\" for $dateStr."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert event: ${e.message}", e)
            AssistantResult.error("Could not create the calendar event: ${e.message}")
        }
    }
}
