package com.alone.tools.providers

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType

class ContactsSearchProvider(private val context: Context) {

    companion object {
        private const val TAG = "ContactsSearchProvider"
    }

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun searchContacts(query: String): AssistantResult {
        if (!hasPermission()) {
            return AssistantResult(
                type = ResultType.ERROR,
                title = "Permission Required",
                summary = "To search your contacts, ALONE needs contacts permission.",
                voiceExplanation = "To find that person, ALONE needs permission to access your contacts.",
                source = "Contacts",
                isSuccess = false
            )
        }

        val cleanQuery = query.trim()
        val items = mutableListOf<ResultItem>()

        try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE
            )

            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val selectionArgs = arrayOf("%$cleanQuery%")

            val cursor: Cursor? = context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (c.moveToNext() && items.size < 5) {
                    val id = c.getString(idCol)
                    val name = c.getString(nameCol) ?: "Unknown"
                    val phone = c.getString(numCol) ?: ""

                    items.add(
                        ResultItem(
                            id = id,
                            title = name,
                            subtitle = phone,
                            details = "Mobile",
                            iconType = "CONTACT",
                            actionPayload = phone
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying contacts: ${e.message}", e)
        }

        if (items.isEmpty()) {
            return AssistantResult(
                type = ResultType.PERSON,
                title = "Contacts",
                summary = "No contacts found matching \"$query\".",
                voiceExplanation = "I couldn't find any contact named $query.",
                source = "Contacts",
                items = emptyList()
            )
        }

        val primary = items.first()
        val actions = mutableListOf<ResultAction>()
        primary.subtitle?.let { phone ->
            actions.add(ResultAction(id = "CALL", label = "Call", actionType = "DIAL", payload = phone))
            actions.add(ResultAction(id = "MESSAGE", label = "Message", actionType = "SMS", payload = phone))
        }

        val voiceMsg = if (items.size == 1) {
            "I found ${primary.title}. Their phone number is ${primary.subtitle}."
        } else {
            "I found ${items.size} contacts matching $query. The first one is ${primary.title}."
        }

        return AssistantResult(
            type = ResultType.PERSON,
            title = primary.title,
            summary = primary.subtitle ?: "",
            items = items,
            source = "Contacts",
            actions = actions,
            voiceExplanation = voiceMsg
        )
    }
}
