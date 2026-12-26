package com.muttaqien.glossaquran

private const val wordingEn = "Explain the Arabic wording."
private const val wordingId = "Jelaskan susunan bahasa Arabnya."

private const val wordingAr = "اشرح التركيب النحوي للآية."
internal val arabicPrompts = listOf("ما المعنى الرئيس لهذه الآية؟", wordingAr)

internal enum class LunaLanguage(val replyRule: String) {
    Auto("Reply only in the language of the latest user question. Choose one language if mixed."),
    English("Reply exclusively in English, even if the user writes in another language."),
    Indonesian("Reply exclusively in Indonesian (Bahasa Indonesia), even for questions written in Arabic or English.");

    val prompts: List<String>
        get() = if (this == Indonesian) listOf("Apa pesan utama ayat ini?", wordingId)
        else listOf("What is the main message of this ayah?", wordingEn)
}

internal fun LunaLanguage.studyPrompts(app: AppLanguage): List<String> = when (promptLanguage(app)) {
    AppLanguage.Arabic -> arabicPrompts
    AppLanguage.Indonesian -> LunaLanguage.Indonesian.prompts
    AppLanguage.English -> LunaLanguage.English.prompts
}

// Estimate language from the prose rather than the script of the quoted study words.
private val englishMarkers = """
    the a an is are was were to of this that it its he they his their who what how why where when which
    does do did can could would should be has have as for from by with or and but not in at on
    here means meaning refers indicates example describes verb noun subject object pronoun word
    verse phrase sentence because there used show shows relationship between explain role
    context grammar message main emphasis difference form purpose these those more makes yes no why faith god mercy
    examples explanation translation conclusion summary each also if then than which we our you your
    us always never will through after before according its may must here other both only one two
    patience brings peace trust prayer learn teaches reminds gratitude guides guidance wisdom kindness
    compassion righteousness forgiveness comes gives strengthens hearts believers sincere hope steadfast
    knows best parable truth warns asks reveals concerns understand remember
""".trim().split(Regex("\\s+")).toSet()
private val indonesianMarkers = """
    yang dan atau tetapi melainkan tidak bukan dengan dalam pada dari di ke untuk sebagai karena
    ini itu ia dia mereka kita ada adalah ialah merupakan apakah bagaimana mengapa apa kapan mana
    kata ayat arti makna berarti menunjukkan menjelaskan merujuk tersebut kalimat bahasa bentuk
    contoh subjek objek kerja ganti sifat peran fungsi digunakan mengandung menegaskan bahwa
    agar lebih jika juga pesan utama hubungan antara penjelasan maksud perbedaan konteks
    jelaskan penggunaannya artinya dapat bisa disebut secara oleh hanya mengajarkan sebutkan ya benar simpulan kesimpulan terjemahan rahmat iman
    setiap selalu sungguh maka setelah sebelum bagi kami kamu engkau mu pun serta telah sudah akan harus
    kesabaran membawa ketenangan sabar doa mengingatkan rasa syukur petunjuk ilmu kasih sayang
    hikmah hidayah ampunan hati ikhlas memberi orang beriman menguatkan baik tetap
    mengetahui perumpamaan kebenaran pelajaran menjawab mengajak memahami
""".trim().split(Regex("\\s+")).toSet()
// These transliterations occur as study terms in otherwise English explanations.
private val sharedTerms = setOf("iman", "sabar", "hikmah", "rahmat", "ayat", "doa", "hidayah", "ilmu", "ikhlas")
private val quranName = Regex("""\bqur['’‘]an\b""")
private val latinWords = Regex("[a-z]+")
private val arabicRun = Regex("""[\u0600-\u06ff]+(?:[ \t]+[\u0600-\u06ff]+)*""")

// Use word formation as supporting evidence for short prose without function words.
// Neutral names and transliterated grammar terms should not decide a sentence's language.
private fun languageSignal(word: String): Int = when {
    word in englishMarkers -> 2
    word in indonesianMarkers -> -2
    word.length < 6 -> 0
    word.endsWith("nya") || word.endsWith("kan") ||
        word.startsWith("ke") && word.endsWith("an") ||
        word.startsWith("meng") || word.startsWith("meny") -> -1
    word.endsWith("ness") || word.endsWith("tion") || word.endsWith("ing") ||
        word.endsWith("ment") || word.endsWith("fully") -> 1
    else -> 0
}

private val clauseBreak = Regex("""[\n.!?؟;:،,]+""")

internal fun LunaLanguage.acceptsProse(text: String): Boolean {
    if (this == LunaLanguage.Auto) return true
    val direction = if (this == LunaLanguage.English) 1 else -1
    var evidence = 0
    // Don't mistake the last syllable of Qur'an for the English article "an".
    for (clause in text.lowercase().replace(quranName, "quran").split(clauseBreak)) {
        if (arabicRun.findAll(clause).any { it.value.count(Char::isLetter) > 55 }) return false
        var balance = 0
        var opposing = 0
        for (match in latinWords.findAll(clause)) {
            if (this == LunaLanguage.English && match.value in sharedTerms) continue
            val score = languageSignal(match.value) * direction
            balance += score
            // A single borrowed term is common. A run of opposing cues indicates a switch.
            if (score > 0) opposing = 0 else opposing -= score
            if (opposing >= 4) return false
        }
        if (balance <= -2) return false
        evidence += balance
    }
    return evidence > 0
}

// Catch a pasted credential even when it follows prose or spans a separate line.
private val pastedKey = Regex("""(?:sk-|AIza|AQ\.)[A-Za-z0-9_.-]{16,}""")
internal fun looksLikeApiKey(question: String): Boolean =
    (question.startsWith("sk-") && question.none { it.isWhitespace() }) || pastedKey.containsMatchIn(question)

internal fun isWordingQuestion(question: String): Boolean {
    val text = question.trim().trimEnd('.', '?', '!', '؟')
    return text.equals(wordingEn.dropLast(1), ignoreCase = true) ||
        text.equals(wordingId.dropLast(1), ignoreCase = true) || text == wordingAr.dropLast(1)
}

internal data class ReplyLine(val text: String, val marker: String?, val heading: Boolean, val arabic: Boolean)

private val bullet = Regex("""^([-*•]|\d{1,3}[.)])\s+""")
private val headingPrefix = Regex("""^#{1,6}\s+""")
private val bold = Regex("""\*\*(.+?)\*\*""")

private val evidenceMarker = Regex("""\[T[1-7](?:, T[1-7])*]""")

// Format the displayed copy only. Keep the original response intact for follow-up questions.
internal fun replyLines(answer: String): List<ReplyLine> =
    answer.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val marker = bullet.find(line)?.groupValues?.get(1)
        val content = line.replaceFirst(bullet, "")
        val heading = headingPrefix.containsMatchIn(content) || bold.matches(content)
        val text = content.replaceFirst(headingPrefix, "").replace(bold, "$1")
        val arabic = text.any { it.isLetter() && it in '\u0600'..'\u06ff' } &&
            evidenceMarker.replace(text, "").none { it.directionality == CharDirectionality.LEFT_TO_RIGHT }
        ReplyLine(text, if (marker == "-" || marker == "*") "•" else marker, heading, arabic)
    }.toList()
