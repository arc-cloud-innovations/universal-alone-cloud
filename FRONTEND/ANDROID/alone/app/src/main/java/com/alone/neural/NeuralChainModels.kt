package com.alone.neural

import org.json.JSONObject

enum class NeuralChainStatus {
    INITIALIZING,
    PERCEIVING,
    REASONING,
    PLANNING,
    EXECUTING,
    WAITING_APPROVAL,
    VERIFYING,
    COMPLETED,
    FAILED,
    HALTED;

    companion object {
        fun fromString(str: String): NeuralChainStatus {
            return entries.find { it.name.equals(str, ignoreCase = true) } ?: INITIALIZING
        }
    }
}

enum class NeuralNodeType {
    PERCEPTION,
    MEMORY_RECALL,
    INTENT_DECOMPOSITION,
    STRATEGY_SELECTION,
    REASONING_CHAIN,
    ACTION_EXECUTION,
    DEVICE_NEXUS,
    CLOUD_TASK,
    OUTPUT_SYNTHESIS,
    VERIFICATION;

    companion object {
        fun fromString(str: String): NeuralNodeType {
            return entries.find { it.name.equals(str, ignoreCase = true) } ?: REASONING_CHAIN
        }
    }
}

data class NeuralChainNode(
    val id: String,
    val chainId: String,
    val userId: String,
    val nodeIndex: Int,
    val parentNodeId: String?,
    val nodeType: NeuralNodeType,
    val title: String,
    val thoughtChain: String?,
    val status: String,
    val confidence: Float,
    val latencyMs: Int,
    val errorMessage: String? = null
) {
    companion object {
        fun fromJson(json: JSONObject): NeuralChainNode {
            return NeuralChainNode(
                id = json.optString("id"),
                chainId = json.optString("chain_id"),
                userId = json.optString("user_id"),
                nodeIndex = json.optInt("node_index", 1),
                parentNodeId = json.optString("parent_node_id").takeIf { it.isNotBlank() },
                nodeType = NeuralNodeType.fromString(json.optString("node_type", "REASONING_CHAIN")),
                title = json.optString("title"),
                thoughtChain = json.optString("thought_chain").takeIf { it.isNotBlank() },
                status = json.optString("status", "PENDING"),
                confidence = json.optDouble("confidence", 1.0).toFloat(),
                latencyMs = json.optInt("latency_ms", 0),
                errorMessage = json.optString("error_message").takeIf { it.isNotBlank() }
            )
        }
    }
}

data class NeuralChain(
    val id: String,
    val userId: String,
    val sessionId: String?,
    val title: String,
    val goal: String,
    val rootPrompt: String?,
    val modelId: String,
    val status: NeuralChainStatus,
    val currentStep: Int,
    val totalSteps: Int,
    val progressPercent: Int,
    val confidenceScore: Float,
    val resultSummary: String?,
    val errorMessage: String?,
    val createdAt: String? = null,
    val completedAt: String? = null
) {
    companion object {
        fun fromJson(json: JSONObject): NeuralChain {
            return NeuralChain(
                id = json.optString("id"),
                userId = json.optString("user_id"),
                sessionId = json.optString("session_id").takeIf { it.isNotBlank() },
                title = json.optString("title"),
                goal = json.optString("goal"),
                rootPrompt = json.optString("root_prompt").takeIf { it.isNotBlank() },
                modelId = json.optString("model_id", "stone-neural-1"),
                status = NeuralChainStatus.fromString(json.optString("status", "INITIALIZING")),
                currentStep = json.optInt("current_step", 0),
                totalSteps = json.optInt("total_steps", 0),
                progressPercent = json.optInt("progress_percent", 0),
                confidenceScore = json.optDouble("confidence_score", 1.0).toFloat(),
                resultSummary = json.opt("result_summary")?.toString(),
                errorMessage = json.optString("error_message").takeIf { it.isNotBlank() },
                createdAt = json.optString("created_at").takeIf { it.isNotBlank() },
                completedAt = json.optString("completed_at").takeIf { it.isNotBlank() }
            )
        }
    }
}

data class NeuralChainTree(
    val chain: NeuralChain,
    val nodes: List<NeuralChainNode>
)
