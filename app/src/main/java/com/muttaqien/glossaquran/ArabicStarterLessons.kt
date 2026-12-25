package com.muttaqien.glossaquran

import androidx.annotation.StringRes

// Practice phrases are ordinary classroom Arabic. Only the final prompt uses the selected Mushaf word.
internal data class StarterExample(
    @StringRes val label: Int, val arabic: String, val reading: String, @StringRes val explanation: Int
)

internal data class StarterLesson(
    val minutes: Int, @StringRes val title: Int, @StringRes val intro: Int,
    val examples: List<StarterExample>, @StringRes val tip: Int,
    @StringRes val question: Int, @StringRes val answer: Int
)

internal val starterLessons = listOf(
    StarterLesson(
        3, R.string.starter_classes, R.string.starter_classes_intro,
        listOf(
            StarterExample(R.string.starter_isim, "دَفْتَرٌ", "daftarun",
                R.string.starter_isim_note),
            StarterExample(R.string.starter_verb, "كَتَبَ", "kataba",
                R.string.starter_verb_note),
            StarterExample(R.string.starter_harf, "فِي دَفْتَرٍ", "fī daftarin",
                R.string.starter_harf_note)
        ),
        R.string.starter_classes_tip, R.string.starter_classes_question, R.string.starter_classes_answer
    ),
    StarterLesson(
        2, R.string.starter_noun, R.string.starter_noun_intro,
        listOf(
            StarterExample(R.string.starter_one, "كِتَابٌ", "kitābun",
                R.string.starter_one_note),
            StarterExample(R.string.starter_two, "كِتَابَانِ", "kitābāni",
                R.string.starter_two_note),
            StarterExample(R.string.starter_many, "كُتُبٌ", "kutubun",
                R.string.starter_many_note)
        ),
        R.string.starter_noun_tip, R.string.starter_noun_question, R.string.starter_noun_answer
    ),
    StarterLesson(
        2, R.string.starter_verb_forms, R.string.starter_verb_forms_intro,
        listOf(
            StarterExample(R.string.starter_past, "كَتَبَ", "kataba",
                R.string.starter_past_note),
            StarterExample(R.string.starter_present, "يَكْتُبُ", "yaktubu",
                R.string.starter_present_note),
            StarterExample(R.string.starter_command, "اُكْتُبْ", "uktub",
                R.string.starter_command_note)
        ),
        R.string.starter_verb_forms_tip, R.string.starter_verb_forms_question, R.string.starter_verb_forms_answer
    ),
    StarterLesson(
        3, R.string.starter_roles, R.string.starter_roles_intro,
        listOf(
            StarterExample(R.string.starter_topic, "الْكِتَابُ جَدِيدٌ", "al-kitābu jadīdun",
                R.string.starter_topic_note),
            StarterExample(R.string.starter_adjective, "الْكِتَابُ الْجَدِيدُ", "al-kitābu l-jadīdu",
                R.string.starter_adjective_note),
            StarterExample(R.string.starter_agent, "قَرَأَ زَيْدٌ كِتَابًا", "qaraʾa Zaydun kitāban",
                R.string.starter_agent_note)
        ),
        R.string.starter_roles_tip, R.string.starter_roles_question, R.string.starter_roles_answer
    ),
    StarterLesson(
        2, R.string.starter_case, R.string.starter_case_intro,
        listOf(
            StarterExample(R.string.starter_nominative, "الْكِتَابُ مُفِيدٌ", "al-kitābu mufīdun",
                R.string.starter_nominative_note),
            StarterExample(R.string.starter_accusative, "فَتَحْتُ الْكِتَابَ", "fataḥtu l-kitāba",
                R.string.starter_accusative_note),
            StarterExample(R.string.starter_genitive, "فِي الْكِتَابِ", "fī l-kitābi",
                R.string.starter_genitive_note)
        ),
        R.string.starter_case_tip, R.string.starter_case_question, R.string.starter_case_answer
    ),
    StarterLesson(
        3, R.string.starter_parts, R.string.starter_parts_intro,
        listOf(
            StarterExample(R.string.starter_possession, "كِتَابُ زَيْدٍ", "kitābu Zaydin",
                R.string.starter_possession_note),
            StarterExample(R.string.starter_suffix, "كِتَابُهُ", "kitābuhu",
                R.string.starter_suffix_note),
            StarterExample(R.string.starter_combined, "فِي كِتَابِهِ", "fī kitābihi",
                R.string.starter_combined_note)
        ),
        R.string.starter_parts_tip, R.string.starter_parts_question, R.string.starter_parts_answer
    )
)
