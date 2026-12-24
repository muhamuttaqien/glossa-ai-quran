# Glossa AI — Discover, Understand, and Reflect on the Qur’an through Prompting.

**v1.5.2 · Android 8.0+ · Kotlin and Jetpack Compose**

Start with a phrase you remember, a word you want to understand, or a question about today’s ayah. Glossa AI brings these questions into a 604-page Madinah Mushaf with Uthmani script and the Hafs reading from Asim.

[Reader guide](docs/reader.md) · [Sources and permissions](docs/sources.md) · [Build and test](#build-and-test)

## Three ways to use Glossa AI

*Select a preview to enlarge it. These interface mockups include an illustrative conversation.*

### Discover · AI Search

Tap **G.** in Search and describe an ayah in your own words. Try **patience during hardship**. Tap the underlined example to edit it, then press **Search**. Glossa AI interprets your description and the app checks suggested passages against the Arabic text on your device. A clear match opens in the Mushaf. If several ayahs match, choose one from the list.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-search.png"><img src="preview/glossa-quran-v1.5.2-search.png" width="620" alt="AI Search with patience during hardship in the search field"></a>
</p>

### Understand · Ayah Chat

Long-press an ayah and open **Glossa AI**. Ask “What is the main message of this ayah?” or choose **Explain the Arabic wording** to explore its grammar. The selected ayah stays in focus, with up to two verses on either side for context.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-ayah.png"><img src="preview/glossa-quran-v1.5.2-ayah.png" width="620" alt="Al-Baqara 2:8 highlighted in the Mushaf with two starter questions"></a>
</p>

### Reflect · Ayah of the Day

Choose one of nine topics or keep **All topics**. Open the daily ayah to listen, then tap **Glossa AI** to ask how the ayah relates to its topic. For example, Ar-Rahmaan 55:5 invites a question about the sun, the moon, and the patterns we observe in nature. Your place in **Continue reading** stays unchanged.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-daily.png"><img src="preview/glossa-quran-v1.5.2-daily.png" width="620" alt="Example Science conversation about Ar-Rahmaan 55:5 with three follow-up questions"></a>
</p>

## Read, study, and listen

- **Read offline.** Browse by surah or juz, jump to `2:255`, or search Arabic text. In **Arabic** search, terms such as `human` and `manusia` find the same verses using a built-in index of word meanings and synonyms.
- **Bookmarks.** Saved ayahs appear in Mushaf order with a white ribbon. Tap a row to open the highlighted ayah.
- **Translation** offers English, Indonesian, or both. The first full translation search downloads and caches both editions.
- **Morphology** covers 77,429 word entries across all 30 juz. Tap a word to explore grammar notes and examples from a glossary of 169 terms.
- **Listen** plays one ayah. **Play** continues through the surah. Select one of six reciters, repeat an ayah range, adjust listening speed, or download recitations for offline use. Audio downloads can continue if the translation service is unavailable.

## Settings and privacy

Choose English, Indonesian, or Arabic and a Light, Sepia, or Dark theme. Back up or restore bookmarks in **Settings → Bookmarks**.

AI is optional. Open **Settings → Smart Assistant** to manage your personal OpenAI API key, reply language, and suggested questions under **Glossa AI**, or view **Cost Estimation** in USD and IDR.

With AI Search enabled, pressing **Search** sends a new description to OpenAI when online. Verse references, cached results and offline searches stay on your device. Chat sends your question, relevant verse context, and up to four previous exchanges. Both can incur API charges. Verify AI explanations against trusted sources.

## Build and test

Use Android Studio with JDK 17 and Android SDK 35. Run `app` in Android Studio or build from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Find the debug APK in `app/build/outputs/apk/debug/`.

Before distributing the app, review the [content credits and licensing terms](docs/sources.md). Some study materials carry noncommercial restrictions.
