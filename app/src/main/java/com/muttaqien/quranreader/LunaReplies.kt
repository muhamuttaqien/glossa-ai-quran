package com.muttaqien.quranreader

private const val wordingEn = "Explain the Arabic wording."
private const val wordingId = "Jelaskan susunan bahasa Arabnya."

private const val wordingAr = "اشرح التركيب النحوي للآية."
internal val arabicPrompts = listOf("ما المعنى الرئيس لهذه الآية؟", wordingAr)

internal enum class LunaLanguage(val replyRule: String) {
    Auto("Reply only in the language of the latest user question. Choose one language if mixed."),
    English("Reply exclusively in English, even if the user writes in another language."),
    Indonesian("Reply exclusively in Indonesian (Bahasa Indonesia), even if asked in English.");

    val prompts: List<String>
        get() = if (this == Indonesian) listOf("Apa pesan utama ayat ini?", wordingId)
        else listOf("What is the main message of this ayah?", wordingEn)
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
