package com.muttaqien.glossaquran

import java.io.IOException
import java.net.URL
import java.util.TimeZone
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal interface StudyClient {
    suspend fun findAyahs(query: String): AyahSearch
    fun answer(
        surah: Surah, ayah: Ayah, language: LunaLanguage, history: List<LunaTurn>, question: String,
        suggestQuestions: Boolean, dailyTopic: DailyTopic? = null
    ): Flow<LunaReply>
}

internal data class GlossaUsage(
    val remaining: Map<GlossaFeature, Int>, val limits: Map<GlossaFeature, Int>,
    val capped: Boolean, val zone: String
)

// One instance per signed-in session. The token is fetched from Firebase for each
// request and never persisted by the reader or forwarded to a personal provider.
internal class GlossaClient(
    private val endpoint: String,
    private val token: suspend () -> String,
    private val current: () -> Boolean,
    private val open: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection }
) : StudyClient {
    val health = ApiHealth()
    init { require(endpoint.startsWith("https://")) }

    suspend fun usage(): GlossaUsage = health.track {
        val data = request("usage")
        fun counts(key: String) = GlossaFeature.entries.associateWith {
            data.getJSONObject(key).getInt(it.route)
        }
        val remaining = counts("remaining")
        val limits = counts("limits")
        require(GlossaFeature.entries.all { remaining.getValue(it) in 0..limits.getValue(it) })
        GlossaUsage(remaining, limits, data.getBoolean("serviceLimitReached"), data.getString("zone"))
    }

    override suspend fun findAyahs(query: String): AyahSearch = health.track {
        require(query.isNotBlank() && query.length <= MAX_AYAH_QUERY && !looksLikeApiKey(query))
        val data = request("search", JSONObject().put("query", query))
        if (data.has("matches") && data.length() == 1) parseLegacyMatches(data) else parseSearchPlan(data)
    }

    override fun answer(
        surah: Surah, ayah: Ayah, language: LunaLanguage, history: List<LunaTurn>, question: String,
        suggestQuestions: Boolean, dailyTopic: DailyTopic?
    ) = flow {
        require(question.isNotBlank() && question.length <= 3000 && !looksLikeApiKey(question))
        require(dailyTopic != DailyTopic.All)
        val wording = isWordingQuestion(question)
        val body = JSONObject().put("ref", "${surah.number}:${ayah.number}").put("question", question)
            .put("language", when (language) {
                LunaLanguage.Auto -> "auto"
                LunaLanguage.English -> "en"
                LunaLanguage.Indonesian -> "id"
            }).put("suggest", suggestQuestions).put("wording", wording)
        if (dailyTopic != null) body.put("topic", dailyTopic.key)
        // Include only recent, complete turns that fit the server's UTF-8 limit.
        val turns = mutableListOf<JSONObject>()
        if (!wording) {
            for (turn in history.asReversed()) {
                if (turns.size == 4) break
                if (turn.question.length !in 1..3000 || turn.answer.length !in 1..4000 ||
                    !language.acceptsProse(turn.answer) || looksLikeApiKey(turn.question) ||
                    looksLikeApiKey(turn.answer)) continue
                turns.add(0, JSONObject().put("question", turn.question).put("answer", turn.answer))
            }
        }
        body.put("history", JSONArray(turns))
        while (turns.isNotEmpty() && body.toString().toByteArray().size > MAX_BODY) {
            turns.removeAt(0)
            body.put("history", JSONArray(turns))
        }
        val result = request(if (dailyTopic == null) "chat" else "daily", body)
        val reply = completedReply(result.toString(), history.map { it.question } + question)
        val grounding = result.optString("grounding")
        val sources = when (grounding) {
            "tafsir" -> sourcesFrom(result.getJSONArray("references"), VerseReference(surah.number, ayah.number))
            "", "insufficient" -> emptyList() // Older hosted revisions have no grounding field.
            else -> error("Unsupported evidence format")
        }
        val answer = reply.answer.withoutSourceLabels(sources, validate = grounding == "tafsir")
        if (!language.acceptsProse(answer)) throw LunaFailure(UiMessage(R.string.reply_mismatch))
        emit(reply.copy(
            answer = answer, sources = sources,
            noteTitle = if (grounding == "insufficient") null else reply.noteTitle,
            followUps = if (suggestQuestions && grounding != "insufficient")
                reply.followUps.filter(language::acceptsProse) else emptyList(),
            legacyServer = !result.has("save_as_note")
        ))
    }.flowOn(Dispatchers.IO).onCompletion { health.complete(it) }

    private suspend fun request(route: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        if (!current()) throw CancellationException()
        val bearer = token()
        if (bearer.isBlank()) throw LunaFailure(UiMessage(R.string.glossa_login))
        val connection = open(URL("$endpoint/v1/$route"))
        try {
            // Await in the parent so cancellation can disconnect a blocked socket.
            async {
                try {
                    currentCoroutineContext().ensureActive()
                    if (!current()) throw CancellationException()
                    connection.apply {
                        instanceFollowRedirects = false
                        useCaches = false
                        connectTimeout = 15_000
                        readTimeout = 60_000
                        setRequestProperty("Authorization", "Bearer $bearer")
                        setRequestProperty("Accept", "application/json")
                        setRequestProperty("X-Time-Zone", TimeZone.getDefault().id)
                        if (route == "search") setRequestProperty("X-Glossa-Search", "concepts-v1")
                        if (body != null) {
                            val bytes = body.toString().toByteArray()
                            require(bytes.size <= MAX_BODY)
                            requestMethod = "POST"
                            doOutput = true
                            setFixedLengthStreamingMode(bytes.size)
                            setRequestProperty("Content-Type", "application/json")
                            setRequestProperty("Idempotency-Key", UUID.randomUUID().toString())
                            outputStream.use { it.write(bytes) }
                        }
                    }
                    val status = connection.responseCode
                    if (status != 200) {
                        // Only read the small error envelope. Never display upstream text.
                        val reason = if (status == 429 || status == 502 || status == 503) {
                            runCatching {
                                connection.errorStream?.bufferedReader()?.use { reader ->
                                    val buffer = CharArray(4096)
                                    var size = 0
                                    while (size < buffer.size) {
                                        val count = reader.read(buffer, size, buffer.size - size)
                                        if (count < 0) break
                                        size += count
                                    }
                                    if (size == buffer.size) null else JSONObject(String(buffer, 0, size)).optString("error")
                                }
                            }.getOrNull()
                        } else null
                        currentCoroutineContext().ensureActive()
                        throw LunaFailure(UiMessage(when (status) {
                            401 -> R.string.glossa_login
                            403 -> R.string.glossa_invited
                            409 -> R.string.glossa_duplicate
                            429 -> if (reason == "service_limit") R.string.glossa_service_limit else R.string.glossa_quota
                            502 -> if (reason == "generation_failed" && (route == "chat" || route == "daily"))
                                R.string.glossa_generation_failed else R.string.api_unavailable
                            503 -> if (reason == "knowledge_unavailable") R.string.tafsir_unavailable else R.string.api_unavailable
                            else -> R.string.api_unavailable
                        }))
                    }
                    val response = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
                    if (!current()) throw CancellationException()
                    if (body == null) response else response.getJSONObject("result")
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw e
                }
            }.await()
        } finally { connection.disconnect() }
    }

    private companion object { const val MAX_BODY = 48 * 1024 }
}
