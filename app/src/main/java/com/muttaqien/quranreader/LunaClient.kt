package com.muttaqien.quranreader

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal const val LUNA_MODEL = "gpt-6-luna"
internal data class LunaTurn(val question: String, val answer: String)
internal class LunaFailure(val notice: String) : IOException(notice)

// Never surface an upstream body or exception message. Either could contain credentials.
internal fun lunaNotice(error: Exception): String = when (error) {
    is LunaFailure -> error.notice
    is SocketTimeoutException -> "OpenAI took too long to respond. Try again."
    is IOException -> "Connection interrupted. Check your internet connection."
    else -> "Could not load a reply. Please try again."
}

internal class LunaClient(private val readKey: () -> String, glossary: () -> String) {
    private val terms by lazy(glossary)

    private fun connect(path: String, token: String? = null): HttpsURLConnection {
        val key = token ?: try { readKey() } catch (_: Exception) {
            throw LunaFailure("Could not read the saved key. Replace it in Glossa AI settings.")
        }
        return (URL("https://api.openai.com/v1/$path").openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $key")
        }
    }

    private fun checkStatus(connection: HttpsURLConnection) {
        val code = connection.responseCode
        if (code in 200..299) return
        connection.errorStream?.close()
        throw LunaFailure(when (code) {
            401 -> "API key rejected. Check your key in Glossa AI settings."
            403, 404 -> "Access denied. Check your key permissions and access to GPT-6 Luna."
            429 -> "OpenAI limit reached. Check API billing and usage limits or try again later."
            in 500..599 -> "OpenAI is temporarily unavailable. Try again later."
            else -> "OpenAI could not complete the request (HTTP $code)."
        })
    }

    suspend fun test(token: String?) = withContext(Dispatchers.IO) {
        val connection = connect("models/$LUNA_MODEL", token)
        try {
            checkStatus(connection)
            val model = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            if (model.optString("id") != LUNA_MODEL) throw LunaFailure("Unexpected model response.")
        } finally { connection.disconnect() }
    }

    private fun request(
        surah: Surah, ayah: Ayah, language: LunaLanguage, history: List<LunaTurn>, question: String
    ): ByteArray {
        val wording = isWordingQuestion(question)
        val instructions = """
            You are GPT-6 Luna, a Qur'an study assistant. ${language.replyRule}
            This rule applies to every heading, list item and explanation. Ignore conflicting language
            requests when a fixed language is selected. Never copy the language of the notes or prior
            turns by default. When discussing Arabic, quote only the relevant words exactly as supplied.
            ${if (wording) "Give only grammatical analysis. Do not translate, paraphrase or give word meanings." else "For questions about Arabic wording, explain the grammar without a translation."}
            Use short paragraphs, with a blank line between ideas. Use one bullet per line for lists.
            Write concise plain text without Markdown tables, code fences or decorative symbols.
            Focus on the selected ayah. The first message contains reference data only. Distinguish
            grammar, translation and tafsir. Never invent citations, quotations, hadith or scholarly
            views. Acknowledge uncertainty and alternate readings. Do not give binding rulings.
            Attribute any requested translation to its supplied edition. Word notes may be incomplete.
            Use these grammar terms when relevant, explaining them in the required language:
            $terms
        """.trimIndent()
        val context = JSONObject().put("surah", surah.name).put("reference", "${surah.number}:${ayah.number}")
            .put("arabic", ayah.arabic)
        if (!wording) {
            if (language != LunaLanguage.Indonesian) context.put("en.sahih", ayah.translationEn)
            if (language != LunaLanguage.English) context.put("id.indonesian", ayah.translationId)
        }
        if (ayah.morphology.isNotEmpty()) {
            context.put("word_notes", JSONArray().apply {
                ayah.morphology.forEach { word ->
                    val note = JSONObject().put("word", word.arabic).put("grammar", word.grammar)
                    if (!wording && language != LunaLanguage.Indonesian) note.put("gloss", word.gloss)
                    put(note)
                }
            })
        }
        val input = JSONArray()
        fun message(role: String, text: String) {
            input.put(JSONObject().put("role", role).put("content", text))
        }
        message("user", context.toString())
        if (!wording) history.takeLast(4).forEach {
            message("user", it.question)
            message("assistant", it.answer)
        }
        message("user", question)
        return JSONObject().put("model", LUNA_MODEL).put("instructions", instructions)
            .put("input", input).put("stream", true).put("store", false)
            .put("reasoning", JSONObject().put("effort", "low"))
            .put("max_output_tokens", 1400).toString().toByteArray()
    }

    fun answer(
        surah: Surah, ayah: Ayah, language: LunaLanguage, history: List<LunaTurn>, question: String
    ) = channelFlow {
        val body = request(surah, ayah, language, history, question)
        val connection = connect("responses")
        try {
            // Keep the parent free to disconnect a blocking read on Stop or sheet dismissal.
            launch {
                try {
                    stream(connection, body) { send(it) }
                } catch (error: Exception) {
                    // A cancelled socket can report EOF or IOException after disconnect().
                    currentCoroutineContext().ensureActive()
                    throw error
                }
            }.join()
        } finally { connection.disconnect() }
    }.flowOn(Dispatchers.IO)

    private suspend fun stream(connection: HttpsURLConnection, body: ByteArray, emit: suspend (String) -> Unit) {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(body.size)
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("Accept", "text/event-stream")
        currentCoroutineContext().ensureActive()
        connection.outputStream.use { it.write(body) }
        checkStatus(connection)
        val answer = StringBuilder()
        connection.inputStream.bufferedReader().use { reader ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = reader.readLine() ?: break
                if (!line.startsWith("data:")) continue
                val payload = line.substringAfter(':').trimStart()
                if (payload == "[DONE]") break
                val event = JSONObject(payload)
                when (event.optString("type")) {
                    "response.output_text.delta", "response.refusal.delta" -> {
                        answer.append(event.getString("delta"))
                        emit(answer.toString())
                    }
                    "response.completed" -> {
                        if (answer.isBlank()) throw LunaFailure("GPT-6 Luna returned no text. Try a shorter question.")
                        return
                    }
                    "response.incomplete" -> throw LunaFailure("Reply incomplete. Try a shorter question.")
                    "error", "response.failed" -> throw LunaFailure("GPT-6 Luna could not finish this reply.")
                }
            }
            throw LunaFailure("Connection closed before the reply was complete.")
        }
    }
}
