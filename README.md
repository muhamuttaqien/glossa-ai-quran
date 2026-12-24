# Glossa AI — Qur'an Version

**v1.5.2 · Android 8.0+ · Kotlin and Jetpack Compose**

Read, listen to and study the Qur'an one ayah at a time. Glossa AI preserves the 604-page Madinah Mushaf layout and its Uthmani script (Hafs from Asim).

[Reader guide](docs/reader.md) · [Sources and permissions](docs/sources.md) · [Light and dark settings preview](preview/glossa-quran-v1.5.2-preview.png)

## Preview

![Glossa AI - Qur'an Version (v1.5.2) — Al-Baqara 2:8 selected in the Mushaf with suggested questions in Light and Dark](preview/glossa-quran-v1.5.2-ayah.png)

*Interface mockup of the Glossa AI tab for Al-Baqara 2:8 in Light and Dark.*

## Start with an ayah

Browse by surah or juz, or search for `2:255`. Long-press an ayah to open three tabs.

| Tab | What you can do |
| --- | --- |
| **Translation** | Read English, Indonesian or both. Bookmark, share or listen to the selected ayah. |
| **Morphology** | Explore 77,429 word entries across all 30 juz. Tap a word for grammar notes and examples from a glossary of 169 terms. |
| **Glossa AI** | Ask about the selected ayah. The assistant can use up to two preceding and two following ayahs for context. |

**Listen** plays a single ayah with speed and repeat controls. **Play** continues through the surah. For memorization, choose **⋮ → Play ayah range** and repeat a passage with one of six reciters.

**Ayah of the Day** offers a verse from one of nine topics or all topics. Opening it keeps your place in **Continue reading**.

## Search and offline access

The Mushaf, Arabic text, morphology notes and concept search work offline from the first launch.

- **Arabic** highlights the Arabic words that match an English or Indonesian search term. For example, `human` and `manusia` return the same verses. Coverage depends on the word glosses and curated synonyms.
- **Translation** finds phrases in the translated text. The first full search downloads and caches both editions.
- Tap **G.** to search by meaning. Type your own phrase or tap the underlined example to fill the search field. Press **Search** to check local data first. If needed, Glossa AI sends only the search phrase to OpenAI. A clear match opens in the Mushaf. For several matches, choose a verse from the list.
- **Audio downloads** lets you save individual surahs or all 114 for a chosen reciter.

## Settings and privacy

Choose English, Indonesian or Arabic for the interface and Light, Sepia or Dark for reading. **Settings → Bookmarks** exports verse references to a text file. Restoring a backup adds only missing bookmarks.

Open **Settings → Info Cost Estimation** for example costs in USD and IDR per AI search and per question about an ayah.

AI features are optional. Manage your personal OpenAI API key in **Settings → Glossa AI**. The gear in each chat offers an on/off switch, reply language and question suggestions. Chat sends your question and relevant verse context to OpenAI. Both chat and online search can incur API charges. Verify explanations against trusted sources.

## Build and test

Use Android Studio with JDK 17 and Android SDK 35. Run `app` in Android Studio or build from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Find the debug APK in `app/build/outputs/apk/debug/`.

Before distributing the app, review the [content credits and licensing terms](docs/sources.md). Some study materials carry noncommercial restrictions.
