package com.muttaqien.glossaquran

import org.json.JSONArray
import org.json.JSONObject

// The same selection controls the destination, credential, model and price.
internal enum class AiProvider(
    val id: String, val company: String, val label: String, val model: String,
    private val base: String, val inputPrice: Double, val outputPrice: Double
) {
    OpenAI("luna", "OpenAI", "GPT-6 Luna", "gpt-6-luna", "https://api.openai.com/v1/", 0.10, 0.50),
    Claude("claude", "Anthropic", "Claude Haiku 5.5", "claude-haiku-5-5", "https://api.anthropic.com/v1/", 0.10, 0.50),
    Gemini("gemini", "Google", "Gemini 3.5 Flash-Lite", "gemini-3.5-flash-lite",
        "https://generativelanguage.googleapis.com/v1beta/", 0.30, 2.50);

    val modelUrl get() = base + "models/" + model
    val generationUrl get() = base + when (this) {
        OpenAI -> "responses"
        Claude -> "messages"
        Gemini -> "models/$model:generateContent"
    }

    fun acceptsKey(key: String): Boolean = key.all { it.code in 33..126 } && when (this) {
        OpenAI -> validOpenAiKey(key)
        Claude -> key.startsWith("sk-ant-") && key.length > 7
        Gemini -> (key.startsWith("AIza") || key.startsWith("AQ.")) && key.length > 4
    }

    fun authenticate(key: String, set: (String, String) -> Unit) {
        if (!acceptsKey(key)) throw LunaFailure(UiMessage(R.string.api_key_rejected))
        when (this) {
            OpenAI -> set("Authorization", "Bearer $key")
            Claude -> {
                set("anthropic-version", "2026-10-21")
                set("x-api-key", key)
            }
            Gemini -> set("x-goog-api-key", key)
        }
    }

    fun matchesModel(result: JSONObject) = when (this) {
        Gemini -> result.optString("name") == "models/$model"
        else -> result.optString("id") == model
    }
}

// Translate only at the API boundary. Every provider receives the same selected
// ayah, filtered history and language instructions. Search never receives chat.
internal fun AiProvider.payload(
    instructions: String, messages: JSONArray, format: JSONObject, search: Boolean
): JSONObject {
    val schema = format.getJSONObject("schema")
    return when (this) {
        AiProvider.OpenAI -> JSONObject().put("model", model).put("store", false)
            .put("instructions", instructions).put("input", messages).put("stream", !search)
            .put("reasoning", JSONObject().put("effort", if (search) "none" else "low"))
            .put("max_output_tokens", if (search) 384 else 1600)
            .put("text", JSONObject().put("format", format))
        AiProvider.Claude -> {
            // Only the search results are an array. Chat uses two named question fields.
            val array = schema.getJSONObject("properties").optJSONObject("matches")
            array?.remove("minItems")
            array?.remove("maxItems")
            val output = JSONObject().put("type", "json_schema").put("schema", schema)
            JSONObject().put("model", model).put("system", instructions).put("messages", messages)
                .put("max_tokens", if (search) 1024 else 2400)
                .put("output_config", JSONObject().put("effort", "low").put("format", output))
        }
        AiProvider.Gemini -> {
            fun part(text: String) = JSONObject().put("text", text)
            val contents = JSONArray()
            for (i in 0 until messages.length()) {
                val message = messages.getJSONObject(i)
                val role = if (message.getString("role") == "assistant") "model" else "user"
                val last = contents.optJSONObject(contents.length() - 1)
                val parts = if (last?.optString("role") == role) last.getJSONArray("parts")
                else JSONArray().also { contents.put(JSONObject().put("role", role).put("parts", it)) }
                parts.put(part(message.getString("content")))
            }
            JSONObject().put("systemInstruction", JSONObject().put("parts", JSONArray().put(part(instructions))))
                .put("contents", contents)
                .put("generationConfig", JSONObject().put("maxOutputTokens", if (search) 768 else 2048)
                    .put("responseMimeType", "application/json").put("responseJsonSchema", schema))
        }
    }
}

// A token limit can interrupt optional metadata after the answer has closed.
// Never recover search results, a partial answer, a refusal or a filtered response.
internal fun AiProvider.completedText(result: JSONObject, search: Boolean): String {
    fun fail(limit: Boolean = false): Nothing {
        val message = when {
            search && limit -> R.string.ai_search_limit
            search -> R.string.ai_search_failed
            limit -> R.string.api_incomplete
            else -> R.string.api_failed
        }
        throw LunaFailure(UiMessage(message))
    }
    val limited: Boolean
    val parts = when (this) {
        AiProvider.Claude -> {
            val reason = result.optString("stop_reason")
            limited = reason == "max_tokens"
            if (reason != "end_turn" && (!limited || search)) fail(limited)
            result.optJSONArray("content") ?: fail(limited)
        }
        AiProvider.Gemini -> {
            val candidate = result.optJSONArray("candidates")?.optJSONObject(0) ?: fail()
            val reason = candidate.optString("finishReason")
            limited = reason == "MAX_TOKENS"
            if (reason != "STOP" && (!limited || search)) fail(limited)
            candidate.optJSONObject("content")?.optJSONArray("parts") ?: fail(limited)
        }
        AiProvider.OpenAI -> error("Use the Responses parser")
    }
    val text = buildString {
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (this@completedText == AiProvider.Claude && part.optString("type") != "text") continue
            if (!part.optBoolean("thought")) append(part.opt("text") as? String ?: continue)
        }
    }.ifBlank { fail(limited) }
    if (!limited) return text
    return JSONObject().put("answer", closedAnswer(text) ?: fail(true)).toString()
}
