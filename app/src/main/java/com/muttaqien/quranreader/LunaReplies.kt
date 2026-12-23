package com.muttaqien.quranreader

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

// Estimate language from the prose rather than the script of the quoted study words.
private val englishMarkers = """
    the a an is are was were to of this that it its he they his their who what how why where when which
    does do did can could would should be has have as for from by with or and but not in at on
    here means meaning refers indicates example describes verb noun subject object pronoun word
    verse phrase sentence because there used show shows relationship between explain role
    context grammar message main emphasis difference form purpose these those more makes yes no why faith god mercy
    meaning examples explanation translation subject object emphasis conclusion summary
""".trim().split(Regex("\\s+")).toSet()
private val indonesianMarkers = """
    yang dan atau tetapi melainkan tidak bukan dengan dalam pada dari di ke untuk sebagai karena
    ini itu ia dia mereka kita ada adalah ialah merupakan apakah bagaimana mengapa apa kapan mana
    kata ayat arti makna berarti menunjukkan menjelaskan merujuk tersebut kalimat bahasa bentuk
    contoh subjek objek kerja ganti sifat peran fungsi digunakan mengandung menegaskan bahwa
    agar lebih jika juga pesan utama hubungan antara penjelasan maksud perbedaan konteks
    jelaskan penggunaannya artinya dapat bisa disebut secara oleh hanya mengajarkan sebutkan ya benar tidak simpulan kesimpulan terjemahan rahmat iman
""".trim().split(Regex("\\s+")).toSet()
private val latinWords = Regex("[a-z]+")
private val arabicRun = Regex("""[\u0600-\u06ff]+(?:[ \t]+[\u0600-\u06ff]+)*""")

internal fun LunaLanguage.acceptsProse(text: String): Boolean {
    if (this == LunaLanguage.Auto) return true
    val expected = if (this == LunaLanguage.English) englishMarkers else indonesianMarkers
    val other = if (this == LunaLanguage.English) indonesianMarkers else englishMarkers
    var total = 0
    var contrary = 0
    for (line in text.lowercase().split(Regex("""[\n.!?؟]+"""))) {
        val words = latinWords.findAll(line).map { it.value }.toList()
        val good = words.count { it in expected }
        val bad = words.count { it in other }
        if (bad > good && (bad >= 2 || good == 0 && words.size <= 3)) return false
        if (arabicRun.findAll(line).any { it.value.count(Char::isLetter) > 55 }) return false
        total += good
        contrary += bad
    }
    return total > contrary
}

// Catch a pasted credential even when it follows prose or spans a separate line.
private val pastedKey = Regex("""\bsk-[A-Za-z0-9_-]{16,}""")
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

// Format the displayed copy only. Keep the original response intact for follow-up questions.
internal fun replyLines(answer: String): List<ReplyLine> =
    answer.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
        val marker = bullet.find(line)?.groupValues?.get(1)
        val content = line.replaceFirst(bullet, "")
        val heading = headingPrefix.containsMatchIn(content) || bold.matches(content)
        val text = content.replaceFirst(headingPrefix, "").replace(bold, "$1")
        val arabic = text.any { it.isLetter() && it in '\u0600'..'\u06ff' } &&
            text.none { it.directionality == CharDirectionality.LEFT_TO_RIGHT }
        ReplyLine(text, if (marker == "-" || marker == "*") "•" else marker, heading, arabic)
    }.toList()
