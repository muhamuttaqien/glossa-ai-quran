package com.muttaqien.glossaquran

import androidx.annotation.StringRes

internal data class StarterExample(
    @StringRes val label: Int, val arabic: String, val reading: String, @StringRes val explanation: Int
)

internal data class StarterLesson(
    @StringRes val title: Int, @StringRes val intro: Int,
    val examples: List<StarterExample>, @StringRes val tip: Int
)

internal val starterLessons = listOf(
    StarterLesson(
        R.string.starter_why, R.string.starter_why_intro,
        listOf(
            // Al-Fatihah 1:5, second word, copied verbatim from morphology/juz1.tsv.
            StarterExample(R.string.starter_fatiha, "نَعْبُدُ", "naʿbudu",
                R.string.starter_fatiha_note)
        ),
        R.string.starter_why_tip
    ),
    StarterLesson(
        R.string.starter_classes, R.string.starter_classes_intro,
        listOf(
            StarterExample(R.string.starter_isim, "قَلَمٌ", "qalamun",
                R.string.starter_isim_note),
            StarterExample(R.string.starter_verb, "كَتَبَ", "kataba",
                R.string.starter_verb_note),
            StarterExample(R.string.starter_harf, "بِقَلَمٍ", "biqalamin",
                R.string.starter_harf_note)
        ),
        R.string.starter_classes_tip
    ),
    StarterLesson(
        R.string.starter_noun, R.string.starter_noun_intro,
        listOf(
            StarterExample(R.string.starter_one, "كِتَابٌ", "kitābun",
                R.string.starter_one_note),
            StarterExample(R.string.starter_two, "كِتَابَانِ", "kitābāni",
                R.string.starter_two_note),
            StarterExample(R.string.starter_many, "كُتُبٌ", "kutubun",
                R.string.starter_many_note)
        ),
        R.string.starter_noun_tip
    ),
    StarterLesson(
        R.string.starter_verb_forms, R.string.starter_verb_forms_intro,
        listOf(
            StarterExample(R.string.starter_past, "كَتَبَ", "kataba",
                R.string.starter_past_note),
            StarterExample(R.string.starter_present, "يَكْتُبُ", "yaktubu",
                R.string.starter_present_note),
            StarterExample(R.string.starter_command, "اُكْتُبْ", "uktub",
                R.string.starter_command_note)
        ),
        R.string.starter_verb_forms_tip
    ),
    StarterLesson(
        R.string.starter_roles, R.string.starter_roles_intro,
        listOf(
            StarterExample(R.string.starter_topic, "الْكِتَابُ جَدِيدٌ", "al-kitābu jadīdun",
                R.string.starter_topic_note),
            StarterExample(R.string.starter_adjective, "الْكِتَابُ الْجَدِيدُ", "al-kitābu l-jadīdu",
                R.string.starter_adjective_note),
            StarterExample(R.string.starter_agent, "قَرَأَ زَيْدٌ كِتَابًا", "qaraʾa Zaydun kitāban",
                R.string.starter_agent_note)
        ),
        R.string.starter_roles_tip
    ),
    StarterLesson(
        R.string.starter_case, R.string.starter_case_intro,
        listOf(
            StarterExample(R.string.starter_nominative, "الْكِتَابُ مُفِيدٌ", "al-kitābu mufīdun",
                R.string.starter_nominative_note),
            StarterExample(R.string.starter_accusative, "فَتَحْتُ الْكِتَابَ", "fataḥtu l-kitāba",
                R.string.starter_accusative_note),
            StarterExample(R.string.starter_genitive, "فِي الْكِتَابِ", "fī l-kitābi",
                R.string.starter_genitive_note)
        ),
        R.string.starter_case_tip
    ),
    StarterLesson(
        R.string.starter_parts, R.string.starter_parts_intro,
        listOf(
            StarterExample(R.string.starter_possession, "كِتَابُ زَيْدٍ", "kitābu Zaydin",
                R.string.starter_possession_note),
            StarterExample(R.string.starter_suffix, "كِتَابُهُ", "kitābuhu",
                R.string.starter_suffix_note),
            StarterExample(R.string.starter_combined, "فِي كِتَابِهِ", "fī kitābihi",
                R.string.starter_combined_note)
        ),
        R.string.starter_parts_tip
    )
)
