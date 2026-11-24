package com.alone.nexus.power

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Sends Wake-on-LAN (WoL) Magic Packets via UDP broadcast
 * to awaken sleeping or closed-lid MacBooks configured with "Wake for network access".
 */
class WakeOnLanManager private constructor(private val context: Context) {

    suspend fun sendMagicPacket(macAddress: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val macBytes = parseMac(macAddress)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid MAC address: $macAddress"))

        try {
            // Construct 102-byte Magic Packet: 6 bytes 0xFF followed by 16 repetitions of MAC
            val bytes = ByteArray(6 + 16 * macBytes.size)
            for (i in 0 until 6) {
                bytes[i] = 0xFF.toByte()
            }
            var offset = 6
            for (i in 0 until 16) {
                System.arraycopy(macBytes, 0, bytes, offset, macBytes.size)
                offset += macBytes.size
            }

            // Target broadcast destinations: port 9 (discard) and port 7 (echo)
            val broadcastTargets = listOf(
                InetAddress.getByName("255.255.255.255"),
                InetAddress.getByName("10.137.210.255"),
                InetAddress.getByName("192.168.1.255"),
                InetAddress.getByName("192.168.43.255")
            )

            DatagramSocket().use { socket ->
                socket.broadcast = true
                for (target in broadcastTargets) {
                    try {
                        for (port in listOf(9, 7)) {
                            val packet = DatagramPacket(bytes, bytes.size, target, port)
                            socket.send(packet)
                        }
                    } catch (_: Exception) {}
                }
            }

            Log.i("WakeOnLanManager", "Dispatched Wake-on-LAN Magic Packet for MAC: $macAddress")
            Result.success(true)
        } catch (e: Exception) {
            Log.e("WakeOnLanManager", "Failed to dispatch WoL magic packet", e)
            Result.failure(e)
        }
    }

    suspend fun wakeMac(macAddresses: List<String>): Boolean = withContext(Dispatchers.IO) {
        var sentAny = false
        // Primary known hardware MACs for user MacBook: "50:a6:d8:bd:e1:0a"
        val targets = (macAddresses + listOf("50:a6:d8:bd:e1:0a")).distinct()
        for (mac in targets) {
            if (mac.isNotBlank() && mac.contains(":")) {
                val res = sendMagicPacket(mac)
                if (res.isSuccess) sentAny = true
            }
        }
        sentAny
    }

    private fun parseMac(macStr: String): ByteArray? {
        val clean = macStr.trim().replace("-", ":")
        val hexParts = clean.split(":")
        if (hexParts.size != 6) return null
        return try {
            val bytes = ByteArray(6)
            for (i in 0 until 6) {
                bytes[i] = hexParts[i].toInt(16).toByte()
            }
            bytes
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: WakeOnLanManager? = null

        fun getInstance(context: Context): WakeOnLanManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WakeOnLanManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
