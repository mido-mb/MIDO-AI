package com.example.data.remote

import com.example.data.model.AiEngine

internal fun temperatureForRequest(engine: AiEngine, value: Float): Double {
    val safeValue = if (value.isFinite()) value else 0.7f
    val range = when (engine) {
        AiEngine.GEMINI -> 0f..2f
        AiEngine.GROQ -> 0f..2f
        AiEngine.OPENROUTER -> 0f..2f
        AiEngine.NVIDIA_NEMOTRON -> 0f..2f
        AiEngine.GROUP -> 0f..2f
    }
    return safeValue.coerceIn(range).toDouble()
}
