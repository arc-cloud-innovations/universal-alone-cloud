package com.alone.nexus.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.alone.nexus.client.StoneNexusClient
import com.alone.nexus.model.NexusQrPayload
import com.alone.nexus.server.StoneNexusServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NexusActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val server = StoneNexusServer.getInstance(context)
        val notifManager = NexusNotificationManager(context)

        when (action) {
            NexusNotificationManager.ACTION_APPROVE_PAIRING -> {
                val pairingId = intent.getStringExtra(NexusNotificationManager.EXTRA_PAIRING_ID) ?: return
                val deviceName = intent.getStringExtra(NexusNotificationManager.EXTRA_DEVICE_NAME) ?: "Device"
                val success = server.approvePairing(pairingId)
                notifManager.dismissNotification(pairingId)
                Handler(Looper.getMainLooper()).post {
                    if (success) {
                        Toast.makeText(context, "$deviceName Authorized & Connected to ALONE Brain!", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Pairing request expired or already processed.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            NexusNotificationManager.ACTION_REJECT_PAIRING -> {
                val pairingId = intent.getStringExtra(NexusNotificationManager.EXTRA_PAIRING_ID) ?: return
                val deviceName = intent.getStringExtra(NexusNotificationManager.EXTRA_DEVICE_NAME) ?: "Device"
                server.rejectPairing(pairingId)
                notifManager.dismissNotification(pairingId)
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(context, "$deviceName connection declined.", Toast.LENGTH_SHORT).show()
                }
            }
            "com.alone.nexus.ACTION_PAIR_AND_TEST" -> {
                val qrRaw = intent.getStringExtra("qr_payload") ?: ""
                val qrJson = if (qrRaw.trim().startsWith("{")) qrRaw else try {
                    String(android.util.Base64.decode(qrRaw.trim(), android.util.Base64.DEFAULT))
                } catch (_: Exception) { qrRaw }
                Log.d("NexusActionReceiver", "Received ACTION_PAIR_AND_TEST with payload: $qrJson")
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val client = StoneNexusClient.getInstance(context)
                        val payloadResult = NexusQrPayload.parse(qrJson.trim())
                        if (payloadResult.isFailure) {
                            Log.e("NexusActionReceiver", "Failed to parse payload: ${payloadResult.exceptionOrNull()?.message}")
                            return@launch
                        }
                        val payload = payloadResult.getOrThrow()
                        Log.d("NexusActionReceiver", "Initiating pairing to ${payload.deviceName} at ${payload.primaryEndpoint}...")
                        val proofResult = client.initiatePairing(payload)
                        if (proofResult.isFailure) {
                            Log.e("NexusActionReceiver", "Initiate pairing failed: ${proofResult.exceptionOrNull()?.message}")
                            return@launch
                        }
                        val proof = proofResult.getOrThrow()
                        val scopesToGrant = (payload.caps + listOf("device.status.read", "device.info.read", "mac.status", "mac.info", "mac.notify", "app.launch", "mac.clipboard.read", "device.action.execute")).distinct()
                        Log.d("NexusActionReceiver", "Pairing initiated. Confirming pairing with capabilities: $scopesToGrant...")
                        val confirmResult = client.confirmPairing(
                            payload,
                            proof,
                            scopesToGrant
                        )
                        if (confirmResult.isFailure) {
                            Log.e("NexusActionReceiver", "Confirm pairing failed: ${confirmResult.exceptionOrNull()?.message}")
                            return@launch
                        }
                        val dev = confirmResult.getOrThrow()
                        Log.d("NexusActionReceiver", "Pairing successful! Device ${dev.deviceName} registered as ACTIVE.")
                        
                        // Execute test operation on Mac
                        Log.d("NexusActionReceiver", "Executing remote operation 'mac.notify' on Mac...")
                        val opResult = client.executeRemoteOperation(
                            deviceId = dev.deviceId,
                            capability = "mac.notify",
                            parameters = mapOf("title" to "ALONE Brain (Samsung)", "message" to "Connected successfully to Mac ALONE Device Agent!")
                        )
                        Log.d("NexusActionReceiver", "Operation result: ${opResult.getOrNull()?.result}")
                    } catch (e: Exception) {
                        Log.e("NexusActionReceiver", "Error during test pairing: ${e.message}", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
