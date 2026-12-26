package com.muttaqien.glossaquran

import java.io.BufferedReader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

internal data class LunaReply(
    val answer: String, val followUps: List<String> = emptyList(), val noteTitle: String? = null,
    val legacyServer: Boolean = false, val sources: List<TafsirSource> = emptyList()
)

// Keep the answer first so it can be displayed while Luna predicts the questions.
internal fun lunaReplyFormat(suggest: Boolean) = JSONObject(lunaSchema(suggest))

internal fun lunaSchema(suggest: Boolean): String = if (!suggest) {
    """
    {
        "type": "json_schema",
        "name": "ayah_answer",
        "strict": true,
        "schema": {
            "type": "object",
            "properties": {
                "answer": {"type": "string"},
                "save_as_note": {"type": "boolean"},
                "note_title": {"type": "string"}
            },
            "required": ["answer", "save_as_note", "note_title"],
            "additionalProperties": false
        }
    }
    """.trimIndent()
} else {
    """
    {
        "type": "json_schema",
        "name": "ayah_reply",
        "strict": true,
        "schema": {
            "type": "object",
            "properties": {
                "answer": {"type": "string"},
                "follow_ups": {
                    "type": "object",
                    "properties": {
                        "main_message": {"type": "string"},
                        "arabic_wording": {"type": "string"}
                    },
                    "required": ["main_message", "arabic_wording"],
                    "additionalProperties": false
                },
                "save_as_note": {"type": "boolean"},
                "note_title": {"type": "string"}
            },
            "required": ["answer", "follow_ups", "save_as_note", "note_title"],
            "additionalProperties": false
        }
    }
    """.trimIndent()
}

private val answerStart = Regex("""^\s*\{\s*"answer"\s*:\s*["]""")

// JSONTokener reads just the first value, ignoring the subsequent questions.
// A temporary closing quote permits partial strings. If an escape or Unicode
// character is split across events, wait for the next delta to finish it.
private fun streamingAnswer(raw: StringBuilder): String? {
    val start = answerStart.find(raw)?.range?.last ?: return null
    val text = try {
        JSONTokener(raw.substring(start) + '"').nextValue() as? String
    } catch (_: JSONException) {
        null
    }
    return text?.takeUnless { it.lastOrNull()?.isHighSurrogate() == true }
}

private val spaces = Regex("""\s+""")
private fun questionKey(text: String) =
    text.trim().trimEnd('?', '؟', '？', '.', '!').trimEnd().replace(spaces, " ").lowercase()

internal fun completedReply(raw: String, asked: List<String>): LunaReply {
    val result = JSONObject(raw)
    val answer = (result.opt("answer") as? String)?.trim().orEmpty()
    if (answer.isBlank()) throw LunaFailure(UiMessage(R.string.api_empty))
    // Only a completed, explicitly approved reply can become a note. Legacy servers omit both fields.
    val title = (result.opt("note_title") as? String)?.trim()?.takeIf {
        result.opt("save_as_note") == true && validNoteText(it, answer) &&
            !it.endsWith('?') && !it.endsWith('؟') && asked.none { q -> questionKey(q) == questionKey(it) }
    }
    // Named provider fields enforce the two topics regardless of JSON key order.
    // The hosted v1 API keeps its ordered list for previously installed readers.
    val pair = result.optJSONObject("follow_ups")
    val array = result.optJSONArray("follow_ups")
    val questions = when {
        pair != null -> listOf(pair.opt("main_message"), pair.opt("arabic_wording"))
        array != null -> List(minOf(array.length(), 3)) { array.opt(it) }
        else -> emptyList()
    }
    val seen = asked.mapTo(mutableSetOf(), ::questionKey)
    val followUps = buildList {
        for (candidate in questions) {
            val text = (candidate as? String)?.trim()?.replace(spaces, " ") ?: continue
            if (text.length !in 2..160 || !text.any(Char::isLetter) || looksLikeApiKey(text)) continue
            if (text.last() !in "?؟？" || !seen.add(questionKey(text))) continue
            add(text)
            if (size == 2) break
        }
    }
    return LunaReply(answer, followUps, title)
}

// A fixed-language preview must contain the whole answer field. JSONTokener
// handles escaped quotes and split Unicode escapes. Never preview metadata.
internal fun closedAnswer(raw: CharSequence): String? {
    val start = answerStart.find(raw)?.range?.last ?: return null
    return try {
        val input = JSONTokener(raw.substring(start))
        val text = input.nextValue() as? String ?: return null
        if (input.nextClean() == ',') text.trim().takeIf { it.isNotEmpty() } else null
    } catch (_: JSONException) {
        null
    }
}

// A terminal event may carry the complete response even if deltas were missing.
// Never piece together separate messages, reasoning, or a refusal.
private fun terminalText(response: JSONObject?, raw: StringBuilder): String {
    if (response == null || !response.has("output")) return raw.toString()
    val output = response.optJSONArray("output") ?: return ""
    var text: String? = null
    for (i in 0 until output.length()) {
        val item = output.optJSONObject(i) ?: return ""
        if (item.optString("type") != "message") continue
        val parts = item.optJSONArray("content") ?: return ""
        if (text != null || parts.length() != 1) return ""
        val part = parts.optJSONObject(0) ?: return ""
        if (part.optString("type") != "output_text") return ""
        text = part.opt("text") as? String ?: return ""
    }
    return text.orEmpty()
}

internal suspend fun readLunaStream(
    reader: BufferedReader, asked: List<String>,
    preview: (suspend (String) -> Unit)? = null, emit: suspend (LunaReply) -> Unit
) {
    val raw = StringBuilder()
    val refusal = StringBuilder()
    var displayed = ""
    while (true) {
        currentCoroutineContext().ensureActive()
        val line = reader.readLine() ?: break
        if (!line.startsWith("data:")) continue
        val payload = line.substringAfter(':').trimStart()
        if (payload == "[DONE]") break
        val event = JSONObject(payload)
        when (event.optString("type")) {
            "response.output_text.delta" -> {
                val delta = event.getString("delta")
                raw.append(delta)
                if (preview != null) {
                    if (displayed.isEmpty() && ',' in delta) {
                        val answer = closedAnswer(raw) ?: continue
                        displayed = answer
                        preview(answer)
                    }
                    continue
                }
                val text = streamingAnswer(raw) ?: continue
                if (text != displayed) {
                    displayed = text
                    emit(LunaReply(text))
                }
            }
            "response.refusal.delta" -> {
                refusal.append(event.getString("delta"))
                emit(LunaReply(refusal.toString()))
            }
            "response.completed" -> {
                if (refusal.isNotBlank()) return
                val text = terminalText(event.optJSONObject("response"), raw)
                if (text.isBlank()) throw LunaFailure(UiMessage(R.string.api_empty))
                emit(completedReply(text, asked))
                return
            }
            "response.incomplete" -> {
                val response = event.optJSONObject("response")
                val reason = response?.optJSONObject("incomplete_details")?.optString("reason")
                val answer = if (reason == "max_output_tokens" && refusal.isEmpty()) {
                    closedAnswer(terminalText(response, raw))
                } else null
                // Only the answer field is complete. Discard all optional metadata.
                emit(LunaReply(answer ?: throw LunaFailure(UiMessage(R.string.api_incomplete))))
                return
            }
            "error", "response.failed" -> throw LunaFailure(UiMessage(R.string.api_failed))
        }
    }
    throw LunaFailure(UiMessage(R.string.api_closed))
}
