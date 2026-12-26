package com.muttaqien.glossaquran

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
    @Test fun mainQuestionUsesTheSameLanguageAsTheStudyPrompts() {
        for (app in AppLanguage.entries) {
            assertEquals("What is the main message of this ayah?", LunaLanguage.English.studyPrompts(app).first())
            assertEquals("Apa pesan utama ayat ini?", LunaLanguage.Indonesian.studyPrompts(app).first())
        }
        assertEquals(arabicPrompts, LunaLanguage.Auto.studyPrompts(AppLanguage.Arabic))
        assertEquals(LunaLanguage.Indonesian.prompts, LunaLanguage.Auto.studyPrompts(AppLanguage.Indonesian))
        assertEquals(LunaLanguage.English.prompts, LunaLanguage.Auto.studyPrompts(AppLanguage.English))
    }

    @Test fun clearingNotesRequiresTheSameNonemptyInventoryThatWasConfirmed() {
        val confirmed = NoteInventory(count = 3, revision = 4L)
        assertTrue(confirmed.canClear(confirmed.copy()))
        assertFalse(confirmed.canClear(confirmed.copy(count = 4)))
        // A new answer can replace a deleted note without changing the count.
        assertFalse(confirmed.canClear(confirmed.copy(revision = 6L)))
        val empty = NoteInventory(count = 0, revision = 7L)
        assertFalse(empty.canClear(empty))
    }

    @Test fun libraryUsesTheMostRecentlyAddedNoteForEachAyahWithoutChangingCounts() {
        val first = NoteGroup(VerseReference(2, 2), count = 5, lastAdded = 7L)
        val second = NoteGroup(VerseReference(2, 10), count = 1, lastAdded = 2L)
        val last = NoteGroup(VerseReference(10, 1), count = 2, lastAdded = 9L)
        val groups = listOf(first, second, last)
        assertEquals(listOf(last, first, second), groups.orderedBy(LibrarySort.DateAdded))
        assertEquals(listOf(first, second, last), groups.orderedBy(LibrarySort.Location))
        assertTrue(emptyList<NoteGroup>().orderedBy(LibrarySort.DateAdded).isEmpty())
    }

    @Test fun editingKeepsIdentityHiddenCitationAndOriginalUntilSaved() {
        val original = StudyNote(VerseReference(2, 153), "Patience • 2:153", "Original")
        val bodyOnly = original.edited("Patience", "Patience", "  New body  ")
        assertEquals(original.copy(body = "New body"), bodyOnly)
        val renamed = original.edited("Patience", " My reflection ", "Updated")
        assertEquals(original.copy(title = "My reflection", body = "Updated"), renamed)
        assertThrows(IllegalArgumentException::class.java) { original.edited("Patience", "", "Updated") }
        assertThrows(IllegalArgumentException::class.java) { original.edited("Patience", "Title", "  ") }
        assertEquals("Original", original.body)
        val legacy = original.copy(body = "Original [T1]", sources = listOf(
            TafsirSource("T1", 30, "2:153", "2:153", "source", 0, "Excerpt")
        ))
        assertEquals(legacy.copy(title = "New title"), legacy.edited("Patience", "New title", "Original"))
        assertEquals("Revised", legacy.edited("Patience", "Patience", "Revised").body)
    }

    @Test fun noteHeadingsHideOnlyTheSelectedVerseCitation() {
        val surah = Surah(2, "Al-Baqara", "سُورَةُ البَقَرَةِ", 286, "")
        fun topic(title: String) = StudyNote(VerseReference(2, 153), title, "Body").topic(surah)
        assertEquals("Kesabaran", topic("Kesabaran dalam QS. Al-Baqarah [2]:153"))
        assertEquals("Kesabaran", topic("Al-Baqara • Ayat 153 — Kesabaran"))
        assertEquals("Patience", topic("Patience (2:153)"))
        assertEquals("Patience", topic("Patience in Surah Al-Baqarah, Verse 153"))
        assertEquals("الصبر", topic("الصبر في سورة البقرة الآية ١٥٣"))
        assertEquals("", topic("Al-Baqara 2:153"))
        assertEquals("Two lessons", topic("Two lessons"))
        assertEquals("Patience", topic("Patience — Al-Baqarah: 2:153"))
        assertEquals("2:153–155", topic("2:153–155"))
        assertEquals("Patience (2:154)", topic("Patience (2:154)"))
        assertEquals("3 ways to persevere", topic("3 ways to persevere"))
    }

    @Test fun automaticHeadingsStayShortWithoutChangingTheAnswerOrManualTitles() {
        val surah = Surah(2, "Al-Baqara", "سُورَةُ البَقَرَةِ", 286, "")
        fun save(title: String) = requireNotNull(
            LunaReply("Full answer.", noteTitle = title).toNote(surah, 153, true, "Reflection")
        )
        assertEquals("Patience and prayer", save("Al-Baqara 2:153 — Patience and prayer").title)
        assertEquals("Makna sabar dan salat", save("Makna sabar dan salat dalam menghadapi ujian").title)
        assertEquals("الصبر على الشدائد", save("الصبر على الشدائد في سورة البقرة الآية ١٥٣").title)
        assertEquals("One two three four five", save("One two three four five six").title)
        assertEquals("x".repeat(40), save("x".repeat(40) + " example").title)
        assertEquals("Reflection", save("x".repeat(41)).title)
        assertEquals("Reflection", save("2:153").title)
        assertEquals("Full answer.", save("One two three four five six").body)
        assertTrue(validNoteText("A longer personal reflection that I chose to keep", "Text"))
    }

    @Test fun onlyCompleteRelevantAnswersAreEligibleForNotes() {
        val surah = Surah(2, "Al-Baqara", "", 286, "")
        val ref = VerseReference(2, 153)
        val question = "Why patience?"
        val raw = JSONObject().put("answer", "Patience brings peace.").put("note_title", "Patience")
        fun parse() = completedReply(raw.toString(), listOf(question))
        assertNull(parse().noteTitle)
        raw.put("save_as_note", "true")
        assertNull(parse().noteTitle)
        raw.put("save_as_note", false)
        assertNull(parse().noteTitle)
        raw.put("save_as_note", true)
        assertNull(parse().toNote(surah, ref.ayah, false, "Reflection"))
        val note = requireNotNull(parse().toNote(surah, ref.ayah, true, "Reflection"))
        assertEquals(ref, note.ref)
        assertEquals("Patience brings peace.", note.body)
        assertEquals("Patience", note.title)
        for (invalid in listOf(" ", "a".repeat(101), "Why patience", question, "sk-" + "x".repeat(24))) {
            raw.put("note_title", invalid)
            assertNull(parse().noteTitle)
        }
        raw.put("note_title", "Test").put("answer", "sk-" + "f".repeat(25))
        assertNull(parse().noteTitle)
    }

    @Test fun incompleteStreamsCannotSaveEvenIfTheJsonAlreadyLooksComplete() = runBlocking {
        val raw = """{"answer":"Study.","save_as_note":true,"note_title":"Reading"}"""
        val stream = "data: " + JSONObject().put("type", "response.output_text.delta").put("delta", raw)
        val replies = mutableListOf<LunaReply>()
        try {
            readLunaStream(stream.reader().buffered(), emptyList()) { replies.add(it) }
            fail("Expected a closed stream")
        } catch (_: LunaFailure) {
            assertTrue(replies.isNotEmpty() && replies.all { it.noteTitle == null })
        }
        val done = stream + "\ndata: {\"type\":\"response.completed\"}"
        readLunaStream(done.reader().buffered(), emptyList()) { replies.add(it) }
        assertEquals(listOf("Reading"), replies.mapNotNull { it.noteTitle })
    }

    @Test fun fixedLanguagePreviewWaitsForTheEntireAnswerAndNeverCreatesAPartialNote() = runBlocking {
        val text = "The word \"peace\", in this verse, means peace."
        val raw = JSONObject.quote(text)
        val parts = listOf("{\"answer\":" + raw.substringBefore(",") + ",",
            raw.substringAfter(","), ",\"save_as_note\":true,", "\"note_title\":\"Peace\"}")
        val body = parts.joinToString("\n") { delta ->
            "data: " + JSONObject().put("type", "response.output_text.delta").put("delta", delta)
        }
        val previews = mutableListOf<String>()
        val replies = mutableListOf<LunaReply>()
        try {
            readLunaStream(body.reader().buffered(), emptyList(), { previews.add(it) }) { replies.add(it) }
            fail("Expected an incomplete response")
        } catch (_: LunaFailure) {
            assertEquals(listOf(text), previews)
            assertTrue(replies.isEmpty())
        }
    }

    @Test fun studyTermsAndQuranSpellingDoNotTriggerFalseLanguageErrors() {
        assertTrue(LunaLanguage.English.acceptsProse("Faith, or iman, shapes the heart."))
        assertTrue(LunaLanguage.English.acceptsProse("The Arabic term, hikmah, refers to wisdom."))
        assertTrue(LunaLanguage.Indonesian.acceptsProse("Al-Qur’an, melalui ayat ini, mengajak kita berpikir."))
        assertTrue(LunaLanguage.English.acceptsProse("Allah knows best."))
        assertFalse(LunaLanguage.English.acceptsProse("This is the main message. Ayat ini mengajarkan kita sabar."))
        assertFalse(LunaLanguage.Indonesian.acceptsProse("Al-Qur'an teaches us patience."))
    }

    @Test fun onlyClosedAnswersSurviveMetadataTokenLimitsAcrossProviders() = runBlocking {
        val answer = "The parable teaches a lesson about \"truth\", even in a small detail."
        val partial = """{"answer":${JSONObject.quote(answer)},"save_as_note":true,"note_title":"A lesson","follow_ups":{"main_message":"Wh"""
        for ((provider, key) in keys) {
            var calls = 0
            suspend fun read(raw: String, filtered: Boolean = false): LunaReply {
                val data = when (provider) {
                    AiProvider.OpenAI -> {
                        val reason = if (filtered) "content_filter" else "max_output_tokens"
                        response(provider, raw, true).substringBefore("data: {\"type\":\"response.completed") +
                            """data: {"type":"response.incomplete","response":{"incomplete_details":{"reason":"$reason"}}}"""
                    }
                    AiProvider.Claude -> response(provider, raw, true)
                        .replace("end_turn", if (filtered) "refusal" else "max_tokens")
                    AiProvider.Gemini -> response(provider, raw, true)
                        .replace("STOP", if (filtered) "SAFETY" else "MAX_TOKENS")
                }
                val client = LunaClient(provider, { key }, { url ->
                    calls++
                    FakeConnection(url, data)
                }, studyWords = { emptyList() }) { "" }
                return client.answer(Surah(2, "", "", 286, ""), Ayah(26, 33, 5, 1, "", "", ""),
                    LunaLanguage.English, emptyList(), "What is the main message of this ayah?", true).toList().last()
            }
            assertEquals(LunaReply(answer), read(partial))
            assertTrue(runCatching { read(partial, filtered = true) }.exceptionOrNull() is LunaFailure)
            assertTrue(runCatching { read("""{"answer":"Incomplete""") }.exceptionOrNull() is LunaFailure)
            assertEquals(3, calls)
        }
    }

    @Test fun finalStreamOutputTakesPrecedenceOverMissingDeltasAndExcludesReasoning() = runBlocking {
        val answer = """{"answer":"The message is clear."}"""
        val response = JSONObject(response(AiProvider.OpenAI, answer, false))
        response.getJSONArray("output").put(JSONObject().put("type", "reasoning"))
        val done = JSONObject().put("type", "response.completed").put("response", response)
        val replies = mutableListOf<LunaReply>()
        readLunaStream("data: $done".reader().buffered(), emptyList()) { replies.add(it) }
        assertEquals(listOf(LunaReply("The message is clear.")), replies)
        response.getJSONArray("output").getJSONObject(0).getJSONArray("content")
            .put(JSONObject().put("type", "refusal"))
        assertTrue(runCatching {
            readLunaStream("data: $done".reader().buffered(), emptyList()) { fail("Unexpected reply") }
        }.exceptionOrNull() is LunaFailure)
    }

    @Test fun wrongLanguageDoesNotFlashBeforeTheFinalCheck() = runBlocking {
        val result = """{"answer":"Ini adalah pesan utama dalam ayat ini.","save_as_note":false,"note_title":""}"""
        val client = LunaClient(AiProvider.OpenAI, { keys.getValue(AiProvider.OpenAI) }, { url ->
            FakeConnection(url, response(AiProvider.OpenAI, result, true))
        }, studyWords = { emptyList() }) { "" }
        val seen = mutableListOf<LunaReply>()
        try {
            client.answer(Surah(2, "", "", 286, ""), Ayah(1, 8, 2, 1, "", "", ""),
                LunaLanguage.English, emptyList(), "What does this mean?", false).toList(seen)
            fail("Expected language mismatch")
        } catch (error: LunaFailure) {
            assertEquals(R.string.reply_mismatch, error.notice.id)
            assertTrue(seen.isEmpty())
        }
    }

    @Test fun noteBackupPreservesUnicodeAndRejectsInvalidOrIncompleteFiles() {
        val chapters = listOf(Surah(1, "Al-Faatiha", "", 7, ""))
        val notes = listOf(StudyNote(VerseReference(1, 2), "Makna", "الحمد لله\nBaris kedua"))
        val output = ByteArrayOutputStream()
        assertEquals(1, NotesBackup.write(output, notes.asSequence()))
        fun read(raw: String) = buildList<StudyNote> {
            NotesBackup.read(raw.byteInputStream(), chapters) { add(it) }
        }
        val file = output.toString("UTF-8")
        assertEquals(notes, read(file))
        val legacy = file.lines().toMutableList()
        legacy[1] = JSONObject(legacy[1]).apply { remove("references") }.toString()
        assertEquals(notes, read(legacy.joinToString("\n")))
        assertFalse(file.contains("question"))
        for (bad in listOf(file.substringBefore("End "), file.replace("End 1", "End 2"), file + "extra",
            file.replace("\"ayah\":2", "\"ayah\":8"), "Glossa AI Quran bookmarks v1\nEnd 0\n")) {
            assertTrue(runCatching { read(bad) }.isFailure)
        }
    }

    private val keys = mapOf(
        AiProvider.OpenAI to "sk-proj-", AiProvider.Claude to "sk-ant-api03-", AiProvider.Gemini to "AQ."
    ).mapValues { it.value + "x".repeat(28) }

    private class FakeConnection(url: URL, val reply: String, val code: Int = 200) : HttpsURLConnection(url) {
        val sent = ByteArrayOutputStream()
        var closed = false
        override fun getOutputStream() = sent
        override fun getInputStream() = reply.byteInputStream()
        override fun getErrorStream() = if (code >= 400) reply.byteInputStream() else null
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

    @Test fun providerPickerUsesApiNames() {
        assertEquals(listOf("Glossa AI API", "OpenAI API", "Anthropic API", "Google API"),
            AiSelection.choices.map { it.name })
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

    @Test fun weeklyLimitsFollowPanelOrder() {
        assertEquals(listOf(R.string.glossa_chat to 250, R.string.daily_ayah to 50, R.string.glossa_search to 50),
            GlossaFeature.entries.map { it.title to it.limit })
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

    @Test fun verifiedLabelsStayOutOfReadingTextAndPersonalNotesRemainIntact() {
        val source = TafsirSource("T1", 60, "1:2", "1:2", "source", 0, "نص تجريبي")
        val sources = listOf(source, source.copy(id = "T2", workId = 40))
        val raw = "First paragraph. [T1, T2]\n\nنص تجريبي [T1]\n\nAI reflection\nPersonal application."
        val clean = "First paragraph.\n\nنص تجريبي\n\nAI reflection\nPersonal application."
        assertEquals(clean, raw.withoutSourceLabels(sources, validate = true))
        assertEquals(clean, raw.withoutSourceLabels(sources))
        assertEquals(raw, raw.withoutSourceLabels(emptyList()))
        val custom = "My [T1] example [2:255] [T5]"
        assertEquals(custom, custom.withoutSourceLabels(sources))
        for (bad in listOf("No source", "Missing [T1]", "Wrong [T1, T3]", "Fake [T4.1] [T1, T2]")) {
            assertTrue(runCatching { bad.withoutSourceLabels(sources, validate = true) }.isFailure)
        }
    }

    @Test fun hostedEvidenceSurvivesEditingAndBackupButNeverEntersTheNextPrompt() = runBlocking {
        val chapter = Surah(1, "Al-Faatiha", "", 7, "")
        val verse = Ayah(2, 2, 1, 1, "", "", "")
        assertTrue(replyLines("نص تجريبي [T1, T2]").single().arabic)
        assertFalse(replyLines("A test [T1]").single().arabic)
        val reference = TafsirSource("T1", 60, "1:2", "1:2", "source", 0, "نص تجريبي")
        val fixture = StudyNote(VerseReference(1, 2), "Reading", "This is a test. [T1]", sources = listOf(reference))
        val result = JSONObject().put("answer", fixture.body).put("save_as_note", true)
            .put("note_title", fixture.title).put("grounding", "tafsir").put("references", fixture.sourcesJson())
        val calls = mutableListOf<FakeConnection>()
        val client = GlossaClient("https://example.invalid", { "test-token" }, { true }) { url ->
            FakeConnection(url, JSONObject().put("result", result).toString()).also { calls.add(it) }
        }
        suspend fun answer(history: List<LunaTurn> = emptyList()) =
            client.answer(chapter, verse, LunaLanguage.English, history, "What does it mean?", false).toList().single()
        val reply = answer()
        assertEquals(listOf(reference), reply.sources)
        assertEquals("This is a test.", reply.answer)
        assertEquals(reply.answer, reply.toNote(chapter, 2, true, "Fallback")?.body)
        val note = requireNotNull(reply.toNote(chapter, 2, true, "Fallback")).edited("Reading", "Title", "Updated")
        val output = ByteArrayOutputStream()
        NotesBackup.write(output, sequenceOf(note))
        fun read(text: String) = buildList { NotesBackup.read(text.byteInputStream(), listOf(chapter)) { add(it) } }
        val file = output.toString("UTF-8")
        assertEquals(listOf(note), read(file))
        assertEquals(listOf(reference), note.sources)
        for (bad in listOf(file.replace("Al-Tabari", "Unknown"), file.replace("1:2", "1:3"), file.replace("T1", "T8"))) {
            assertTrue(runCatching { read(bad) }.isFailure)
        }
        answer(listOf(LunaTurn("What?", reply.answer, reply.sources)))
        assertFalse(calls.last().sent.toString("UTF-8").contains(reference.excerpt))
        assertFalse(calls.last().sent.toString("UTF-8").contains("[T1]"))
        result.put("answer", "This is a test. [T2]")
        assertTrue(runCatching { answer() }.isFailure)
        result.put("answer", "This is a test. [T1]\n\nHere is a related point.").put("supplemented", true)
        val mixed = answer()
        assertEquals("This is a test.\n\nHere is a related point.", mixed.answer)
        assertEquals(listOf(reference), mixed.sources)
        result.remove("grounding")
        result.put("answer", "Here is a related point.").put("references", JSONArray())
        val independent = answer()
        assertTrue(independent.sources.isEmpty())
        assertEquals("Here is a related point.", independent.answer)
        assertEquals("Reading", independent.noteTitle)
        result.put("answer", "This is a reply from the previous server.").put("grounding", "insufficient")
        assertNull(answer().noteTitle)
    }

    @Test fun hostedPlanIsValidatedWithoutRetryOrMixingLegacyResults() = runBlocking {
        val plan = JSONObject("""{"intent":"patience","primary_concepts":["patience"],
            "secondary_concepts":[],"related_concepts":[]}""")
        var calls = 0
        val client = GlossaClient("https://example.invalid", { "test-token" }, { true }) { url ->
            calls++
            FakeConnection(url, JSONObject().put("result", plan).toString())
        }
        assertEquals(SearchPlan("patience", listOf("patience"), emptyList(), emptyList()),
            client.findAyahs("patience"))
        plan.put("matches", JSONArray())
        assertTrue(runCatching { client.findAyahs("patience") }.exceptionOrNull() is LunaFailure)
        plan.remove("matches")
        for (invalid in listOf(JSONArray(), JSONArray().put(1), JSONArray().put(" "),
            JSONArray().put("x".repeat(65)), JSONArray(List(7) { "patience" }))) {
            plan.put("primary_concepts", invalid)
            assertTrue(runCatching { client.findAyahs("patience") }.exceptionOrNull() is LunaFailure)
        }
        assertEquals(7, calls)
    }

    @Test fun hostedRoutesUseOnlyFirebaseAndKeepDailyFollowUpsSeparate() = runBlocking {
        val calls = mutableListOf<FakeConnection>()
        val client = GlossaClient("https://example.invalid", { "test-token" }, { true }) { url ->
            val reply = when (url.path) {
                "/v1/usage" -> """{"limits":{"search":50,"chat":250,"daily":50},"remaining":{"search":3,"chat":4,"daily":5},"serviceLimitReached":false,"zone":"Asia/Jakarta"}"""
                "/v1/search" -> """{"result":{"matches":[{"ref":"2:153","cue":"استعينوا بالصبر والصلاة"}]}}"""
                else -> """{"result":{"answer":"Patience brings peace.","follow_ups":["How?"],"save_as_note":true,"note_title":"Patience"}}"""
            }
            FakeConnection(url, reply).also { calls.add(it) }
        }
        val usage = client.usage()
        assertEquals("Asia/Jakarta", usage.zone)
        assertEquals(listOf(4, 5, 3), usage.remaining.values.toList())
        assertEquals(listOf(250, 50, 50), usage.limits.values.toList())
        assertEquals("GET", calls.single().requestMethod)
        assertNull(calls.single().getRequestProperty("Idempotency-Key"))
        assertEquals("2:153", (client.findAyahs("patience") as LegacyMatches).candidates.single().ref)
        assertEquals("concepts-v1", calls.last().getRequestProperty("X-Glossa-Search"))
        assertEquals(1, JSONObject(calls.last().sent.toString("UTF-8")).length())
        val chapter = Surah(2, "Al-Baqara", "", 286, "")
        val ayah = Ayah(255, 262, 42, 3, "local-only", "id-text", "en-text")
        val history = (1..6).map { LunaTurn("prior-$it", "The main message is patience.") }
        val reply = client.answer(chapter, ayah, LunaLanguage.English, history,
            "What is the message?", true, DailyTopic.Theology).toList().single()
        assertEquals(listOf("How?"), reply.followUps)
        assertEquals("Patience", reply.noteTitle)
        val payload = JSONObject(calls.last().sent.toString("UTF-8"))
        assertEquals("2:255", payload.getString("ref"))
        assertEquals("theology", payload.getString("topic"))
        assertEquals("en", payload.getString("language"))
        assertEquals(4, payload.getJSONArray("history").length())
        assertEquals("prior-3", payload.getJSONArray("history").getJSONObject(0).getString("question"))
        assertFalse(payload.toString().contains("local-only"))
        val wording = client.answer(chapter, ayah, LunaLanguage.Auto, history,
            "Explain the Arabic wording.", false).toList().single()
        assertTrue(wording.followUps.isEmpty())
        assertEquals("Patience", wording.noteTitle)
        val chat = JSONObject(calls.last().sent.toString("UTF-8"))
        assertFalse(chat.has("topic"))
        assertTrue(chat.getBoolean("wording"))
        assertEquals(0, chat.getJSONArray("history").length())
        assertEquals(listOf("/v1/usage", "/v1/search", "/v1/daily", "/v1/chat"), calls.map { it.url.path })
        for (call in calls) {
            assertTrue(call.closed)
            assertFalse(call.instanceFollowRedirects)
            assertEquals("Bearer test-token", call.getRequestProperty("Authorization"))
            assertEquals(java.util.TimeZone.getDefault().id, call.getRequestProperty("X-Time-Zone"))
        }
        assertEquals(3, calls.drop(1).map {
            assertEquals("POST", it.requestMethod)
            java.util.UUID.fromString(it.getRequestProperty("Idempotency-Key"))
        }.distinct().size)
    }

    @Test fun hostedErrorsNeverRetryOrExposeProviderErrors() = runBlocking {
        for ((status, expected) in mapOf(401 to R.string.glossa_login, 403 to R.string.glossa_invited,
            409 to R.string.glossa_duplicate, 429 to R.string.glossa_quota, 503 to R.string.api_unavailable,
            302 to R.string.api_unavailable)) {
            var count = 0
            val client = GlossaClient("https://example.invalid", { "test" }, { true }) { url ->
                count++
                FakeConnection(url, "private", status)
            }
            val failure = runCatching { client.findAyahs("patience") }.exceptionOrNull() as LunaFailure
            assertEquals(expected, failure.notice.id)
            assertEquals(when (status) {
                401, 403 -> ApiStatus.Rejected
                409 -> ApiStatus.Unverified
                else -> ApiStatus.Problem
            }, client.health.status)
            assertEquals(1, count)
        }
    }

    @Test fun hostedChatDistinguishesReservedRequestsFromLimitsAndGatewayErrors() = runBlocking {
        for ((status, reply, expected) in listOf(
            Triple(429, """{"error":"service_limit"}""", R.string.glossa_service_limit),
            Triple(429, """{"error":"feature_limit"}""", R.string.glossa_quota),
            Triple(502, """{"error":"generation_failed"}""", R.string.glossa_generation_failed),
            Triple(502, "<html>gateway</html>", R.string.api_unavailable),
            Triple(502, " ".repeat(4096) + """{"error":"generation_failed"}""", R.string.api_unavailable),
            Triple(503, """{"error":"knowledge_unavailable"}""", R.string.tafsir_unavailable)
        )) {
            var count = 0
            val client = GlossaClient("https://example.invalid", { "test" }, { true }) { url ->
                count++
                FakeConnection(url, reply, status)
            }
            val failure = runCatching {
                client.answer(Surah(1, "", "", 7, ""), Ayah(1, 1, 1, 1, "", "", ""),
                    LunaLanguage.English, emptyList(), "Explain.", true).toList()
            }.exceptionOrNull() as LunaFailure
            assertEquals(expected, failure.notice.id)
            assertEquals(when (status) {
                401, 403 -> ApiStatus.Rejected
                409 -> ApiStatus.Unverified
                else -> ApiStatus.Problem
            }, client.health.status)
            assertEquals(1, count)
        }
    }

    @Test fun hostedRejectsStaleSessionsAndWrongLanguage() = runBlocking {
        var active = false
        var count = 0
        val client = GlossaClient("https://example.invalid", { "test" }, { active }) { url ->
            count++
            FakeConnection(url, """{"result":{"answer":"This is the main message."}}""")
        }
        assertTrue(runCatching { client.usage() }.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        active = true
        assertTrue(runCatching { client.findAyahs("sk-" + "x".repeat(25)) }.isFailure)
        assertEquals(0, count)
        val failure = runCatching {
            client.answer(Surah(2, "", "", 286, ""), Ayah(1, 8, 2, 1, "", "", ""),
                LunaLanguage.Indonesian, emptyList(), "Jelaskan.", true).toList()
        }.exceptionOrNull() as LunaFailure
        assertEquals(R.string.reply_mismatch, failure.notice.id)
        assertEquals(1, count)
    }

    @Test fun hostedHistoryFitsTheUtf8LimitAndKeepsNewestTurns() = runBlocking {
        val calls = mutableListOf<FakeConnection>()
        val client = GlossaClient("https://example.invalid", { "test" }, { true }) { url ->
            FakeConnection(url, """{"result":{"answer":"OK"}}""").also { calls.add(it) }
        }
        val history = (1..4).map { LunaTurn("q$it" + "あ".repeat(2900), "あ".repeat(3900)) }
        client.answer(Surah(2, "", "", 286, ""), Ayah(1, 8, 2, 1, "", "", ""),
            LunaLanguage.Auto, history, "Follow up", false).toList()
        val body = calls.single().sent
        assertTrue(body.size() <= 48 * 1024)
        val turns = JSONObject(body.toString("UTF-8")).getJSONArray("history")
        assertEquals(2, turns.length())
        assertTrue(turns.getJSONObject(0).getString("question").startsWith("q3"))
        assertTrue(turns.getJSONObject(1).getString("question").startsWith("q4"))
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

    @Test fun twoQuestionTopicsKeepTheirOrderAndLegacyArraysCannotShowAThirdOption() {
        fun suggestions(data: String) = completedReply(
            """{"answer":"Answer","follow_ups":$data}""", listOf("Asked?")).followUps
        assertEquals(listOf("Apa pesan utamanya?", "Mengapa bentuk kata ini?"),
            suggestions("""{"arabic_wording":"Mengapa bentuk kata ini?","main_message":"Apa pesan utamanya?"}"""))
        assertEquals(listOf("What lesson?", "Why this verb?"),
            suggestions("""["What lesson?", "Why this verb?", "Another?"]"""))
        assertEquals(listOf("Why?"), suggestions("""["Asked?", "Why?", "Why?"]"""))
        assertTrue(suggestions("""{"main_message":"Asked?", "arabic_wording":false}""").isEmpty())
    }

    @Test fun eachProviderTestsTheKeySearchesAndAnswersWithTheSameContext() = runBlocking {
        val data = """{"intent":"patience in adversity","primary_concepts":["patience hardship"],
            "secondary_concepts":["steadfast"],"related_concepts":[]}"""
        val reply = """{"answer":"Patience brings peace.","follow_ups":{"arabic_wording":"Why use this verb form?","main_message":"How does patience help?"},"save_as_note":true,"note_title":"Patience"}"""
        for ((provider, key) in keys) {
            val calls = mutableListOf<FakeConnection>()
            val client = LunaClient(provider, { key }, { url ->
                val result = when (calls.size) {
                    0 -> JSONObject().put("id", provider.model).put("name", "models/" + provider.model).toString()
                    1 -> response(provider, data, false)
                    else -> response(provider, reply, true)
                }
                FakeConnection(url, result).also { calls.add(it) }
            }, studyWords = { ref ->
                assertEquals(VerseReference(2, 21), ref)
                listOf(MorphologyWord("لفظ", "selected gloss", "selected grammar"))
            }) { "glossary" }
            client.test(null)
            assertEquals(provider.modelUrl, calls.single().url.toString())
            assertEquals(0, calls.single().sent.size())
            assertEquals(SearchPlan("patience in adversity", listOf("patience hardship"),
                listOf("steadfast"), emptyList()),
                client.findAyahs("patience during hardship"))
            val search = calls.last().sent.toString("UTF-8")
            assertTrue(search.contains("patience during hardship"))
            assertTrue(search.contains("paraphrases") && search.contains("primary_concepts"))
            assertFalse(search.contains("glossary"))
            assertFalse(search.contains("matches"))
            assertEquals(provider != AiProvider.Claude, search.contains("maxItems"))
            val chapter = Surah(2, "Al-Baqara", "", 286, "")
            val ayah = Ayah(21, 28, 4, 1, "selected", "translationID", "translationEN",
                precedingArabic = listOf("before1", "before2"), followingArabic = listOf("after1", "after2"))
            val turns = listOf(LunaTurn("prior", "The main message is patience."))
            val responses = client.answer(chapter, ayah, LunaLanguage.English, turns, "What is the message?", true).toList()
            assertEquals(LunaReply("Patience brings peace.", listOf("How does patience help?", "Why use this verb form?"), "Patience"), responses.last())
            if (provider == AiProvider.OpenAI) {
                assertEquals(listOf(LunaReply("Patience brings peace.")), responses.dropLast(1))
            } else assertEquals(1, responses.size)
            val chat = calls.last().sent.toString("UTF-8")
            for (term in listOf("selected", "2:19", "2:23", "before1", "after2", "prior", "translationEN", "follow_ups", "main_message", "arabic_wording")) {
                assertTrue(term, chat.contains(term))
            }
            assertTrue(chat.contains("selected gloss") && chat.contains("selected grammar"))
            assertFalse(chat.contains("translationID"))
            assertTrue(chat.contains("everyday language"))
            assertTrue(chat.contains("well-established general knowledge"))
            assertTrue(chat.contains("Skip stock refusals"))
            assertTrue(chat.contains("without direct quotations"))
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
            val disabled = client.answer(chapter, ayah, LunaLanguage.English, turns,
                "Explain the Arabic wording.", false).toList()
            assertTrue(disabled.isNotEmpty() && disabled.all { it.followUps.isEmpty() })
            val grammar = calls.last().sent.toString("UTF-8")
            assertTrue(grammar.contains("selected grammar"))
            assertFalse(grammar.contains("selected gloss"))
            assertFalse(grammar.contains("translationEN"))
            assertFalse(grammar.contains("The main message is patience."))
            assertFalse(grammar.contains("follow_ups"))
            assertTrue(grammar.contains("save_as_note") && grammar.contains("note_title"))
            assertTrue(grammar.contains("at most 5 words and 40 characters"))
            assertFalse(search.contains("save_as_note"))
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
            }, studyWords = { error("Unexpected morphology lookup") }) { "" }
            val failure = assertThrows(LunaFailure::class.java) { runBlocking { client.findAyahs("query") } }
            assertEquals(R.string.api_key_rejected, failure.notice.id)
            assertEquals(ApiStatus.Rejected, client.health.status)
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

    @Test fun healthRecoversWithoutPollingAndIgnoresCancellation() = runBlocking {
        val statuses = listOf(401, 429, 503, 200).iterator()
        val client = GlossaClient("https://example.invalid", { "token" }, { true }) { url ->
            FakeConnection(url, """{"result":{"answer":"OK"}}""", statuses.next())
        }
        assertEquals(ApiStatus.Unverified, client.health.status)
        for (expected in listOf(ApiStatus.Rejected, ApiStatus.Problem, ApiStatus.Problem, ApiStatus.Ready)) {
            runCatching {
                client.answer(Surah(2, "", "", 286, ""), Ayah(1, 8, 2, 1, "", "", ""),
                    LunaLanguage.Auto, emptyList(), "Explain", false).toList()
            }
            assertEquals(expected, client.health.status)
        }
        assertFalse(statuses.hasNext())
        client.health.complete(kotlinx.coroutines.CancellationException())
        assertEquals(ApiStatus.Ready, client.health.status)
    }

    @Test fun invalidGeminiKeyIsRedAndQuotaIsYellow() = runBlocking {
        val client = LunaClient(AiProvider.Gemini, { keys.getValue(AiProvider.Gemini) }, { url ->
            FakeConnection(url, """{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}""", 400)
        }, studyWords = { emptyList() }) { "" }
        runCatching { client.findAyahs("patience") }
        assertEquals(ApiStatus.Rejected, client.health.status)
        val other = ApiHealth()
        other.track { GlossaUsage(mapOf(GlossaFeature.Chat to 0), emptyMap(), false, "UTC") }
        assertEquals(ApiStatus.Problem, other.status)
        runCatching { other.track<Unit> { throw java.net.SocketTimeoutException() } }
        assertEquals(ApiStatus.Problem, other.status)
        other.track { Unit }
        assertEquals(ApiStatus.Ready, other.status)
        assertEquals(ApiStatus.Rejected, client.health.status)
    }

    @Test fun apiResultsSurviveReopeningAndRemainIndependent() {
        val saved = mutableMapOf<String, String?>()
        fun open(scope: String) = ApiHealth().apply { attach(saved[scope]) { saved[scope] = it } }
        val first = open("account-a")
        first.complete(null)
        open("account-b").complete(java.net.SocketTimeoutException())
        open("personal").complete(LunaFailure(UiMessage(R.string.api_key_rejected)))
        assertEquals(ApiStatus.Ready, open("account-a").status)
        assertEquals(ApiStatus.Problem, open("account-b").status)
        assertEquals(ApiStatus.Rejected, open("personal").status)
        assertEquals(ApiStatus.Unverified, open("new").status)
        first.complete(kotlinx.coroutines.CancellationException())
        assertEquals(ApiStatus.Ready, open("account-a").status)
    }

    @Test fun replacingCredentialsDiscardsOldStatusAndIgnoresLateResults() {
        var saved: String? = "Ready"
        fun open() = ApiHealth().apply { attach(saved) { saved = it } }
        val old = open()
        old.detach()
        val replacement = open()
        replacement.record(ApiStatus.Unverified)
        old.complete(null)
        assertNull(saved)
        assertEquals(ApiStatus.Unverified, open().status)
        replacement.record(ApiStatus.Ready)
        old.complete(java.io.IOException())
        assertEquals(ApiStatus.Ready, open().status)
        saved = "obsolete"
        assertEquals(ApiStatus.Unverified, open().status)
    }
}
