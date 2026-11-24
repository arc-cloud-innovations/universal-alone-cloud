package com.alone.notifications.classifier

import com.alone.notifications.model.AloneMessageEvent
import java.util.LinkedHashMap

/**
 * Lightweight, thread-safe in-memory cache to prevent duplicate or reposted
 * notifications from triggering redundant assistant voice announcements.
 *
 * Employs an LRU sliding window bounded to 100 entries and a 5-minute expiry threshold.
 */
class NotificationDuplicateFilter(
    private val maxCacheSize: Int = 100,
    private val expiryDurationMs: Long = 5 * 60 * 1000L // 5 minutes
) {

    private data class CacheEntry(
        val contentHash: Int,
        val timestamp: Long
    )

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, CacheEntry>(maxCacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
            return size > maxCacheSize
        }
    }

    /**
     * Checks if the given event has already been processed recently.
     * Returns true if it is a DUPLICATE (should be ignored).
     * Returns false if it is NEW (caches it and allows processing).
     */
    fun isDuplicate(event: AloneMessageEvent): Boolean {
        val now = System.currentTimeMillis()
        val contentHash = computeContentHash(event)
        val cacheKey = "${event.packageName}:${event.notificationKey}"

        synchronized(lock) {
            pruneExpired(now)

            val existing = cache[cacheKey]
            if (existing != null) {
                // If content hash is identical and not expired, consider it duplicate
                if (existing.contentHash == contentHash && (now - existing.timestamp) < expiryDurationMs) {
                    return true
                }
            }

            // Record this new / updated notification
            cache[cacheKey] = CacheEntry(contentHash = contentHash, timestamp = now)
            return false
        }
    }

    /**
     * Removes an entry when the notification is removed from Android notification bar.
     */
    fun onNotificationRemoved(key: String) {
        synchronized(lock) {
            val iter = cache.keys.iterator()
            while (iter.hasNext()) {
                val k = iter.next()
                if (k.endsWith(key)) {
                    iter.remove()
                }
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            cache.clear()
        }
    }

    private fun pruneExpired(now: Long) {
        val iter = cache.values.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.timestamp > expiryDurationMs) {
                iter.remove()
            }
        }
    }

    private fun computeContentHash(event: AloneMessageEvent): Int {
        var result = event.packageName.hashCode()
        result = 31 * result + (event.title?.hashCode() ?: 0)
        result = 31 * result + (event.messagePreview?.hashCode() ?: 0)
        return result
    }
}
