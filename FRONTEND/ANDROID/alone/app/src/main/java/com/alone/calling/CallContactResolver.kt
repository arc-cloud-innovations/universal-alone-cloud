package com.alone.calling

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

data class ContactEntry(
    val id: String,
    val displayName: String,
    val phoneNumbers: List<String>
)

sealed class ContactResolutionResult {
    data class Resolved(val contact: ContactEntry, val phoneNumber: String) : ContactResolutionResult()
    data class MultipleContacts(val candidates: List<ContactEntry>) : ContactResolutionResult()
    data class MultiplePhoneNumbers(val contact: ContactEntry, val numbers: List<String>) : ContactResolutionResult()
    object NotFound : ContactResolutionResult()
    object PermissionRequired : ContactResolutionResult()
}

/**
 * Deterministic contact resolver with strict normalization:
 * Exact -> Normalized -> Case-insensitive -> Whitespace-normalized -> Apostrophe-normalized.
 * Never guesses when ambiguous.
 */
open class CallContactResolver(private val context: Context) {

    companion object {
        private const val TAG = "CallContactResolver"

        /**
         * Normalizes name by unifying apostrophes, trimming, and collapsing whitespace.
         */
        fun normalizeName(raw: String): String {
            return raw
                .replace("’", "'")
                .replace("‘", "'")
                .replace("`", "'")
                .trim()
                .replace(Regex("\\s+"), " ")
        }

        /**
         * Strips apostrophes and non-alphanumeric chars for loose fallback matching.
         */
        fun stripApostrophes(raw: String): String {
            return normalizeName(raw).replace("'", "").replace(Regex("\\s+"), " ")
        }

        /**
         * Strips emojis, symbols, and special decorative characters while retaining alphanumeric characters and spaces.
         */
        fun stripEmojisAndSymbols(raw: String): String {
            return normalizeName(raw)
                .replace(Regex("[^a-zA-Z0-9\\s']"), "")
                .trim()
                .replace(Regex("\\s+"), " ")
        }
    }

    open fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Resolves contact by target name, applying strict deterministic resolution order.
     */
    fun resolve(query: String, explicitPhoneNumber: String? = null): ContactResolutionResult {
        if (!hasPermission()) {
            return ContactResolutionResult.PermissionRequired
        }

        // If explicit phone number is already provided and valid, verify format
        if (!explicitPhoneNumber.isNullOrBlank() && PhoneNumberResolver.isValidPhoneNumber(explicitPhoneNumber)) {
            val contact = queryContactsByName(query).firstOrNull() ?: ContactEntry(
                id = "direct",
                displayName = query.ifBlank { explicitPhoneNumber },
                phoneNumbers = listOf(explicitPhoneNumber)
            )
            return ContactResolutionResult.Resolved(contact, explicitPhoneNumber)
        }

        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return ContactResolutionResult.NotFound
        }

        // If query itself is a direct phone number
        if (PhoneNumberResolver.isValidPhoneNumber(cleanQuery)) {
            val entry = ContactEntry(
                id = "direct_number",
                displayName = cleanQuery,
                phoneNumbers = listOf(cleanQuery)
            )
            return ContactResolutionResult.Resolved(entry, cleanQuery)
        }

        val allContacts = queryContactsByName(cleanQuery)
        if (allContacts.isEmpty()) {
            return ContactResolutionResult.NotFound
        }

        val normQuery = normalizeName(cleanQuery)
        val strippedQuery = stripApostrophes(cleanQuery)
        val symbolStrippedQuery = stripEmojisAndSymbols(cleanQuery)

        // 1. Exact match (exact string, case-sensitive)
        val exactMatches = allContacts.filter { it.displayName == cleanQuery }
        val matchedContacts = when {
            exactMatches.size == 1 -> exactMatches
            exactMatches.size > 1 -> exactMatches

            // 2. Exact match after apostrophe & whitespace normalization (case-sensitive)
            allContacts.filter { normalizeName(it.displayName) == normQuery }.isNotEmpty() ->
                allContacts.filter { normalizeName(it.displayName) == normQuery }

            // 3. Case-insensitive exact match
            allContacts.filter { normalizeName(it.displayName).equals(normQuery, ignoreCase = true) }.isNotEmpty() ->
                allContacts.filter { normalizeName(it.displayName).equals(normQuery, ignoreCase = true) }

            // 4. Emoji / Symbol stripped exact match (e.g. "Appu" matching "Appu🍷" or "Amma" matching "Amma❤️❤️")
            symbolStrippedQuery.isNotBlank() && allContacts.filter { stripEmojisAndSymbols(it.displayName).equals(symbolStrippedQuery, ignoreCase = true) }.isNotEmpty() ->
                allContacts.filter { stripEmojisAndSymbols(it.displayName).equals(symbolStrippedQuery, ignoreCase = true) }

            // 5. Apostrophe-stripped match (e.g. "its me" vs "it's me")
            allContacts.filter { stripApostrophes(it.displayName).equals(strippedQuery, ignoreCase = true) }.isNotEmpty() ->
                allContacts.filter { stripApostrophes(it.displayName).equals(strippedQuery, ignoreCase = true) }

            // 6. Prefix match as fallback
            allContacts.filter { stripEmojisAndSymbols(it.displayName).startsWith(symbolStrippedQuery, ignoreCase = true) }.isNotEmpty() ->
                allContacts.filter { stripEmojisAndSymbols(it.displayName).startsWith(symbolStrippedQuery, ignoreCase = true) }

            else -> emptyList()
        }

        if (matchedContacts.isEmpty()) {
            return ContactResolutionResult.NotFound
        }

        // If multiple distinct contacts matched
        if (matchedContacts.size > 1) {
            val distinctNames = matchedContacts.map { it.displayName }.distinct()
            if (distinctNames.size > 1) {
                return ContactResolutionResult.MultipleContacts(matchedContacts)
            }
        }

        val chosenContact = matchedContacts.first()
        val uniqueNumbers = PhoneNumberResolver.resolveUniqueNumbers(chosenContact.phoneNumbers)

        return when {
            uniqueNumbers.isEmpty() -> ContactResolutionResult.NotFound
            uniqueNumbers.size == 1 -> ContactResolutionResult.Resolved(chosenContact, uniqueNumbers.first())
            else -> ContactResolutionResult.MultiplePhoneNumbers(chosenContact, uniqueNumbers)
        }
    }

    /**
     * Queries Android Contacts Provider for contacts matching query.
     */
    open fun queryContactsByName(nameQuery: String): List<ContactEntry> {
        val result = mutableMapOf<String, Pair<String, MutableList<String>>>()

        try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            val cleanQuery = nameQuery.trim()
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

                while (c.moveToNext()) {
                    val id = c.getString(idCol) ?: continue
                    val name = c.getString(nameCol) ?: "Unknown"
                    val phone = c.getString(numCol) ?: continue

                    val pair = result.getOrPut(id) { Pair(name, mutableListOf()) }
                    pair.second.add(phone)
                }
            }

            // Fallback: If LIKE query yielded nothing, query all phone contacts to match emojis/symbols locally
            if (result.isEmpty()) {
                val allCursor = context.contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )
                allCursor?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numCol = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

                    while (c.moveToNext()) {
                        val id = c.getString(idCol) ?: continue
                        val name = c.getString(nameCol) ?: "Unknown"
                        val phone = c.getString(numCol) ?: continue

                        val pair = result.getOrPut(id) { Pair(name, mutableListOf()) }
                        pair.second.add(phone)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying contacts: ${e.message}", e)
        }

        return result.map { (id, pair) ->
            ContactEntry(
                id = id,
                displayName = pair.first,
                phoneNumbers = pair.second
            )
        }
    }
}
