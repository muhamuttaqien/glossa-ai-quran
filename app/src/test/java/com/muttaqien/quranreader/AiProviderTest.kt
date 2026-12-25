package com.muttaqien.quranreader

import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiProviderTest {
    private val keys = mapOf(
        AiProvider.OpenAI to "sk-proj-", AiProvider.Claude to "sk-ant-api03-", AiProvider.Gemini to "AQ."
    ).mapValues { it.value + "x".repeat(28) }

    private class FakeConnection(url: URL, val reply: String, val code: Int = 200) : HttpsURLConnection(url) {
        val sent = ByteArrayOutputStream()
        var closed = false
        override fun getOutputStream() = sent
        override fun getInputStream() = reply.byteInputStream()
        override fun getResponseCode() = code
        override fun connect() = Unit
        override fun disconnect() { closed = true }
        override fun usingProxy() = false
        override fun getCipherSuite() = "test"
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates() = emptyArray<Certificate>()
    }

    @Test fun glossaIsTheKeylessDefaultAndCannotBorrowAPersonalKey() {
        val selection = AiSelection.restore(null, emptySet())
        assertEquals(AiSelection.Glossa, selection)
        assertEquals(selection, AiSelection.choices.first())
        assertEquals(4, AiSelection.choices.distinctBy { it.id }.size)
        assertEquals(selection, AiSelection.restore(selection.id, keys.keys))
        assertEquals(selection, AiSelection.restore("unknown", keys.keys))
        assertNull(selection.personal)
        assertFalse(selection.configured(keys.keys))
        assertTrue(selection.canSave("", false))
        for (key in keys.values) assertFalse(selection.canSave(key, true))
    }

    @Test fun personalOptionsStillRequireTheirOwnCredential() {
        for ((provider, key) in keys) {
            val selection = AiSelection.restore(provider.id, emptySet())
            assertSame(provider, selection.personal)
            assertFalse(selection.configured(keys.keys - provider))
            assertTrue(selection.configured(keys.keys))
            assertFalse(selection.canSave("", false))
            assertTrue(selection.canSave("", true))
            assertTrue(selection.canSave(key, false))
            assertFalse(selection.canSave("invalid", true))
        }
    }

    @Test fun plannedLimitsAreSeparateForTheThreeGlossaFeatures() {
        assertEquals(mapOf(R.string.glossa_search to 10, R.string.glossa_chat to 10, R.string.daily_ayah to 10),
            GlossaFeature.entries.associate { it.title to it.limit })
    }

    @Test fun providerSelectionKeepsExistingOpenAiKeysAndRejectsOtherCredentials() {
        assertEquals(AiProvider.OpenAI, AiSelection.restore(null, setOf(AiProvider.OpenAI)).personal)
        assertEquals("luna", AiProvider.OpenAI.id)
        assertEquals(3, AiProvider.entries.map { it.id }.distinct().size)
        for ((provider, key) in keys) {
            assertSame(provider, AiSelection.restore(provider.id, keys.keys).personal)
            assertTrue(looksLikeApiKey("text $key"))
            assertFalse(provider.acceptsKey("$key\n"))
            for (other in AiProvider.entries - provider) {
                val headers = mutableMapOf<String, String>()
                assertThrows(LunaFailure::class.java) {
                    other.authenticate(key) { name, value -> headers[name] = value }
                }
                assertTrue(headers.isEmpty())
            }
        }
        assertTrue(AiProvider.Gemini.acceptsKey("AIza" + "x".repeat(34)))
        assertEquals("USD\u00a00.00059  ·  IDR\u00a010.88",
            CostExample.Search.amounts(AppLanguage.English, AiProvider.Gemini))
        assertEquals("USD\u00a00,00190  ·  IDR\u00a035,04",
            CostExample.Question.amounts(AppLanguage.Indonesian, AiProvider.Gemini))
        assertEquals(CostExample.Search.amounts(AppLanguage.English),
            CostExample.Search.amounts(AppLanguage.English, AiProvider.Claude))
    }

    private fun response(provider: AiProvider, text: String, chat: Boolean): String {
        val block = JSONObject().put("text", text)
        return when (provider) {
            AiProvider.OpenAI -> if (chat) {
                val event = JSONObject().put("type", "response.output_text.delta").put("delta", text)
                "data: $event\n\ndata: {\"type\":\"response.completed\"}\n\n"
            } else {
                val message = JSONObject().put("type", "message")
                    .put("content", JSONArray().put(block.put("type", "output_text")))
                JSONObject().put("status", "completed").put("output", JSONArray().put(message)).toString()
            }
            AiProvider.Claude -> JSONObject().put("stop_reason", "end_turn").put("content", JSONArray()
                .put(JSONObject().put("type", "thinking").put("text", "ignored"))
                .put(block.put("type", "text"))).toString()
            AiProvider.Gemini -> {
                val parts = JSONArray().put(JSONObject().put("thought", true).put("text", "ignored")).put(block)
                val candidate = JSONObject().put("finishReason", "STOP").put("content", JSONObject().put("parts", parts))
                JSONObject().put("candidates", JSONArray().put(candidate)).toString()
            }
        }
    }

    @Test fun eachProviderTestsTheKeySearchesAndAnswersWithTheSameContext() = runBlocking {
        val data = """{"matches":[{"ref":"2:153","cue":"استعينوا بالصبر والصلاة"}]}"""
        val reply = """{"answer":"Patience brings peace.","follow_ups":["Why?","Why?","How?"]}"""
        for ((provider, key) in keys) {
            val calls = mutableListOf<FakeConnection>()
            val client = LunaClient(provider, { key }, { url ->
                val result = when (calls.size) {
                    0 -> JSONObject().put("id", provider.model).put("name", "models/" + provider.model).toString()
                    1 -> response(provider, data, false)
                    else -> response(provider, reply, true)
                }
                FakeConnection(url, result).also { calls.add(it) }
            }) { "glossary" }
            client.test(null)
            assertEquals(provider.modelUrl, calls.single().url.toString())
            assertEquals(0, calls.single().sent.size())
            assertEquals(listOf(AyahCandidate("2:153", "استعينوا بالصبر والصلاة")),
                client.findAyahs("patience during hardship"))
            val search = calls.last().sent.toString("UTF-8")
            assertTrue(search.contains("patience during hardship"))
            assertFalse(search.contains("glossary"))
            val chapter = Surah(2, "Al-Baqara", "", 286, "")
            val ayah = Ayah(21, 28, 4, 1, "selected", "translationID", "translationEN",
                precedingArabic = listOf("before1", "before2"), followingArabic = listOf("after1", "after2"))
            val turns = listOf(LunaTurn("prior", "The main message is patience."))
            val responses = client.answer(chapter, ayah, LunaLanguage.English, turns, "What is the message?", true).toList()
            assertEquals(LunaReply("Patience brings peace.", listOf("Why?", "How?")), responses.single())
            val chat = calls.last().sent.toString("UTF-8")
            for (term in listOf("selected", "2:19", "2:23", "before1", "after2", "prior", "translationEN", "follow_ups")) {
                assertTrue(term, chat.contains(term))
            }
            assertFalse(chat.contains("translationID"))
            val body = JSONObject(chat)
            when (provider) {
                AiProvider.OpenAI -> assertFalse(body.getBoolean("store"))
                AiProvider.Claude -> {
                    assertEquals("json_schema", body.getJSONObject("output_config").getJSONObject("format").getString("type"))
                    assertFalse(chat.contains("maxItems"))
                }
                AiProvider.Gemini -> {
                    assertEquals("model", body.getJSONArray("contents").getJSONObject(1).getString("role"))
                    assertEquals("application/json", body.getJSONObject("generationConfig").getString("responseMimeType"))
                }
            }
            client.answer(chapter, ayah, LunaLanguage.English, turns, "Explain the Arabic wording.", false).toList()
            val grammar = calls.last().sent.toString("UTF-8")
            assertFalse(grammar.contains("translationEN"))
            assertFalse(grammar.contains("The main message is patience."))
            assertFalse(grammar.contains("follow_ups"))
            assertEquals(4, calls.size)
            for (call in calls) {
                assertTrue(call.closed)
                assertFalse(call.instanceFollowRedirects)
                if (call != calls.first()) assertEquals(provider.generationUrl, call.url.toString())
                assertFalse(call.url.toString().contains(key))
                assertFalse(call.sent.toString("UTF-8").contains(key))
                val header = when (provider) {
                    AiProvider.OpenAI -> "Authorization"
                    AiProvider.Claude -> "x-api-key"
                    AiProvider.Gemini -> "x-goog-api-key"
                }
                assertTrue(call.getRequestProperty(header).endsWith(key))
            }
        }
    }

    @Test fun incompleteResponsesAndDeniedCredentialsNeverRetryWithAnotherProvider() {
        for ((provider, key) in keys) {
            var calls = 0
            val client = LunaClient(provider, { key }, { url ->
                calls++
                FakeConnection(url, "", 401)
            }) { "" }
            val failure = assertThrows(LunaFailure::class.java) { runBlocking { client.findAyahs("query") } }
            assertEquals(R.string.api_key_rejected, failure.notice.id)
            assertEquals(1, calls)
        }
        val partial = JSONObject("""{"stop_reason":"max_tokens","candidates":[{"finishReason":"MAX_TOKENS"}]}""")
        for (provider in listOf(AiProvider.Claude, AiProvider.Gemini)) {
            assertEquals(R.string.ai_search_limit, assertThrows(LunaFailure::class.java) {
                provider.completedText(partial, true)
            }.notice.id)
            assertThrows(LunaFailure::class.java) { provider.completedText(JSONObject(), false) }
        }
    }
}
