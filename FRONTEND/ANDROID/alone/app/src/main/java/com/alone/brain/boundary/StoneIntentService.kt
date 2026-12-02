package com.alone.brain.boundary

import android.content.Context
import android.util.Log
import com.alone.actions.ActionResult
import com.alone.brain.StoneClient
import com.alone.brain.StructuredIntent

/**
 * Stone 1.0 Network Boundary — Intent Service
 *
 * Enforces strict boundary:
 * - Stone receives ONLY the user query (never raw battery, hardware, or private system dumps).
 * - Stone determines the abstract intent (e.g. domain="device", action="battery_status").
 * - Android executes the collection and fetches real hardware values.
 * - The spoken answer is constructed with genuine device data.
 */
class StoneIntentService(
    private val context: Context,
    private val stoneClient: StoneClient = StoneClient(),
    private val intentRouter: IntentRouter = IntentRouter(context)
) {

    companion object {
        private const val TAG = "StoneIntentService"
    }

    /**
     * Executes the full pipeline:
     * User query -> Stone Intent Understanding -> IntentRouter -> Android Agent -> Real Device -> Response
     */
    suspend fun processQuery(userQuery: String): Pair<StructuredIntent, ActionResult> {
        Log.i(TAG, "Processing user query through Stone boundary: \"$userQuery\"")

        // 1. Stone only parses user intent — receives NO raw device/sensor telemetry
        val intent = stoneClient.queryIntent(userQuery)

        // 2. Android Agent Layer executes collection and actions
        val result = intentRouter.route(intent)

        return Pair(intent, result)
    }
}

typealias MistralIntentService = StoneIntentService
