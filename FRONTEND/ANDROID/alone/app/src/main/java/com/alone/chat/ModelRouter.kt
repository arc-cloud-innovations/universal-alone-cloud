package com.alone.chat

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.modelDataStore by preferencesDataStore(name = "alone_model_settings")

/**
 * Discovers and tracks installed Ollama models and manages role mappings.
 */
class ModelRegistry(private val context: Context, private val ollamaClient: OllamaClient) {

    companion object {
        val KEY_DEFAULT_MODEL = stringPreferencesKey("model_default")
        val KEY_REASONING_MODEL = stringPreferencesKey("model_reasoning")
        val KEY_CODING_MODEL = stringPreferencesKey("model_coding")
        val KEY_VISION_MODEL = stringPreferencesKey("model_vision")
        val KEY_EMBEDDING_MODEL = stringPreferencesKey("model_embedding")
        val KEY_OLLAMA_ENDPOINT = stringPreferencesKey("ollama_endpoint")

        const val FALLBACK_MODEL = "llama3:latest"
    }

    private var cachedModels: List<OllamaModel> = emptyList()

    suspend fun refreshModels(): List<OllamaModel> {
        val models = ollamaClient.listModels()
        cachedModels = models
        return models
    }

    fun getCachedModels(): List<OllamaModel> = cachedModels

    val defaultModelFlow: Flow<String> = context.modelDataStore.data.map { prefs ->
        prefs[KEY_DEFAULT_MODEL] ?: cachedModels.firstOrNull()?.name ?: FALLBACK_MODEL
    }

    val reasoningModelFlow: Flow<String> = context.modelDataStore.data.map { prefs ->
        prefs[KEY_REASONING_MODEL] ?: cachedModels.firstOrNull { it.capabilities.contains(ModelRole.REASONING) }?.name ?: FALLBACK_MODEL
    }

    val codingModelFlow: Flow<String> = context.modelDataStore.data.map { prefs ->
        prefs[KEY_CODING_MODEL] ?: cachedModels.firstOrNull { it.capabilities.contains(ModelRole.CODING) }?.name ?: FALLBACK_MODEL
    }

    val visionModelFlow: Flow<String> = context.modelDataStore.data.map { prefs ->
        prefs[KEY_VISION_MODEL] ?: cachedModels.firstOrNull { it.capabilities.contains(ModelRole.VISION) }?.name ?: ""
    }

    val endpointFlow: Flow<String> = context.modelDataStore.data.map { prefs ->
        prefs[KEY_OLLAMA_ENDPOINT] ?: OllamaClient.DEFAULT_BASE_URL
    }

    suspend fun setDefaultModel(model: String) {
        context.modelDataStore.edit { it[KEY_DEFAULT_MODEL] = model }
    }

    suspend fun setReasoningModel(model: String) {
        context.modelDataStore.edit { it[KEY_REASONING_MODEL] = model }
    }

    suspend fun setCodingModel(model: String) {
        context.modelDataStore.edit { it[KEY_CODING_MODEL] = model }
    }

    suspend fun setVisionModel(model: String) {
        context.modelDataStore.edit { it[KEY_VISION_MODEL] = model }
    }

    suspend fun setEndpoint(url: String) {
        context.modelDataStore.edit { it[KEY_OLLAMA_ENDPOINT] = url }
        ollamaClient.baseUrl = url
    }
}

/**
 * Selects the optimal Ollama model based on task role and user settings with safe fallback.
 */
class ModelRouter(private val registry: ModelRegistry) {

    suspend fun route(category: TaskCategory): String {
        val installed = registry.getCachedModels()
        val defaultModel = registry.defaultModelFlow.first()

        return when (category) {
            TaskCategory.CODING -> {
                val codingModel = registry.codingModelFlow.first()
                if (installed.any { it.name.equals(codingModel, ignoreCase = true) }) {
                    codingModel
                } else defaultModel
            }
            TaskCategory.REASONING -> {
                val reasoningModel = registry.reasoningModelFlow.first()
                if (installed.any { it.name.equals(reasoningModel, ignoreCase = true) }) {
                    reasoningModel
                } else defaultModel
            }
            TaskCategory.IMAGE_ANALYSIS -> {
                val visionModel = registry.visionModelFlow.first()
                if (visionModel.isNotBlank() && installed.any { it.name.equals(visionModel, ignoreCase = true) }) {
                    visionModel
                } else {
                    // Vision model not configured or not installed
                    ""
                }
            }
            else -> defaultModel
        }
    }
}
