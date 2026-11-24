package com.alone.brain

/**
 * STONE 1.0 Architecture and Configuration for ALONE.
 * Independent Foundation Model & Search + Research Intelligence Engine.
 * Zero external LLM dependencies (No Mistral, Ollama, OpenAI, Gemini).
 */
object StoneConfig {
    // 1. Google Antigravity Cloud Bridge Intelligence Models
    const val MODEL_ANTIGRAVITY_AUTO = "antigravity-auto"
    const val MODEL_ANTIGRAVITY_CODE = "antigravity-code"
    const val MODEL_ANTIGRAVITY_FAST = "antigravity-fast"
    const val MODEL_ANTIGRAVITY_DEEP = "antigravity-deep"

    // Backwards compatibility mappings ensuring zero references to Ministral/Mistral
    const val MODEL_MINISTRAL_3B = MODEL_ANTIGRAVITY_FAST
    const val MODEL_MINISTRAL_8B = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_MISTRAL_NEMO = MODEL_ANTIGRAVITY_CODE
    const val MODEL_CODESTRAL = MODEL_ANTIGRAVITY_CODE
    const val MODEL_PIXTRAL = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_MISTRAL_SMALL = MODEL_ANTIGRAVITY_DEEP
    const val MODEL_MISTRAL_LARGE = MODEL_ANTIGRAVITY_DEEP

    // Aliases mapped directly to Antigravity models
    const val MODEL_LARGE = MODEL_ANTIGRAVITY_DEEP
    const val MODEL_MEDIUM = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_SMALL = MODEL_ANTIGRAVITY_FAST

    // Legacy Stone model aliases pointing directly to Antigravity models
    const val MODEL_STONE_1_0 = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_STONE_RESEARCH = MODEL_ANTIGRAVITY_DEEP
    const val MODEL_STONE_FAST = MODEL_ANTIGRAVITY_FAST
    const val MODEL_CONTROL_STONE = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_STONE_NEXUS = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_MINISTRAL_14B = MODEL_ANTIGRAVITY_DEEP
    const val MODEL_CODESTRAL_EMBED = MODEL_ANTIGRAVITY_CODE
    const val MODEL_EMBED = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_OCR = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_MODERATION = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_SHIELDSTRAL = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_LEANSTRAL = MODEL_ANTIGRAVITY_AUTO
    const val MODEL_VOXTRAL_TRANSCRIBE = MODEL_ANTIGRAVITY_FAST
    const val MODEL_VOXTRAL_REALTIME = MODEL_ANTIGRAVITY_FAST
    const val MODEL_VOXTRAL_TTS = MODEL_ANTIGRAVITY_FAST
    const val MODEL_VOXTRAL = MODEL_ANTIGRAVITY_FAST

    // 2. STONE 1.0 & CONTROL STONE 1.0 REST API Endpoints
    var aloneServerUrl: String = "https://aloneengine.vercel.app"
    val DEFAULT_BASE_URL: String get() = "$aloneServerUrl/v1"
    val ENDPOINT_MODEL1_CHAT: String get() = "$aloneServerUrl/v1/model1/chat"
    val ENDPOINT_MODEL1_HEALTH: String get() = "$aloneServerUrl/v1/model1/health"
    val ENDPOINT_MODEL1_BENCHMARK: String get() = "$aloneServerUrl/v1/model1/benchmark"
    val ENDPOINT_SEARCH: String get() = "$aloneServerUrl/stone/search"
    val ENDPOINT_DEEP_SEARCH: String get() = "$aloneServerUrl/stone/deep-search"
    val ENDPOINT_RESEARCH: String get() = "$aloneServerUrl/stone/research"
    val ENDPOINT_RESEARCH_DEEP: String get() = "$aloneServerUrl/stone/deep-research"
    val ENDPOINT_GENERATE: String get() = "$DEFAULT_BASE_URL/generate"
    val ENDPOINT_HEALTH: String get() = "$DEFAULT_BASE_URL/health"
    val ENDPOINT_CHAT: String get() = "$aloneServerUrl/stone/chat"
    val ENDPOINT_NEURAL_PIPELINE: String get() = "$aloneServerUrl/v1/neural/pipeline"
    val ENDPOINT_PIPELINE: String get() = "$aloneServerUrl/v1/pipeline/run"
    val ENDPOINT_MODELS: String get() = "$aloneServerUrl/v1/ai/models"
    val ENDPOINT_CONTROL_EXECUTE: String get() = "$aloneServerUrl/control/execute"
    val ENDPOINT_ALONE_EXECUTE: String get() = "$aloneServerUrl/alone/execute"
    val ENDPOINT_STONE_TASKS: String get() = "$aloneServerUrl/api/stone/tasks"

    // Compatibility endpoints
    val ENDPOINT_CONVERSATIONS: String get() = "$DEFAULT_BASE_URL/conversations"
    val ENDPOINT_AGENTS: String get() = "$DEFAULT_BASE_URL/agents"
    val ENDPOINT_OCR: String get() = "$DEFAULT_BASE_URL/ocr"
    val ENDPOINT_EMBEDDINGS: String get() = "$DEFAULT_BASE_URL/embeddings"
    val ENDPOINT_MODERATION: String get() = "$DEFAULT_BASE_URL/moderations"

    var isServerRouted: Boolean = true

    // 3. Built-in Agent Tools
    const val TOOL_WEB_SEARCH = "stone_search"
    const val TOOL_WEB_SEARCH_PREMIUM = "stone_deep_research"
    const val TOOL_CODE_INTERPRETER = "stone_code"
    const val TOOL_IMAGE_GENERATION = "stone_image"
    const val TOOL_DOCUMENT_LIBRARY = "stone_docs"

    const val DEFAULT_TIMEOUT_SECONDS = 30L
    const val DEFAULT_MAX_RETRIES = 2

    var activeModel: String = MODEL_ANTIGRAVITY_AUTO
    var activeEffort: ReasoningEffort = ReasoningEffort.MEDIUM
    var activeChatMode: ChatMode = ChatMode.AUTO
    var activeBaseUrl: String = DEFAULT_BASE_URL
    var timeoutSeconds: Long = DEFAULT_TIMEOUT_SECONDS
    var maxRetries: Int = DEFAULT_MAX_RETRIES
}

enum class ReasoningEffort(
    val displayName: String,
    val level: String,
    val maxTokens: Int,
    val description: String
) {
    LOW("Low", "low", 512, "Fast & concise responses with rapid turnaround"),
    MEDIUM("Medium", "medium", 1536, "Balanced reasoning with multi-step validation"),
    HIGH("High", "high", 4096, "Deep exhaustive reasoning with maximum context & detail")
}

enum class ChatMode {
    AUTO,
    FAST,
    SEARCH,
    DEEP_SEARCH,
    RESEARCH,
    DEEP_RESEARCH,
    ANDROID_CONTROL,
    CODE,
    VISION,
    CREATIVE
}

// Backward compatibility alias for existing callers
typealias MistralConfig = StoneConfig

