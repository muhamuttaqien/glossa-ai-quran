# Glossa AI Qur'an — Discover, Understand, and Reflect on the Qur'an.

**v1.8.6 · Android 8.0+ · Kotlin and Jetpack Compose**

Glossa brings the 604-page Madinah Mushaf to Android in Uthmani script, following the Hafs reading from Asim. Switch between the Arabic page and English or Indonesian translations, listen to a recitation, or explore the grammar of a single word.

[Three ways to use Glossa AI](#three-ways-to-use-glossa-ai) · [Reader features](#read-study-and-listen) · [Offline use](#reading-offline) · [AI setup](#choose-an-ai-provider) · [Build and test](#build-and-test) · [Credits](#credits)

## Getting started

Tap **Start reading** to open Al-Fatihah 1:1, or browse by **Surah** or **Juz**. The next time you open Glossa, **Continue reading** takes you back to your saved ayah.

In **Translation**, read the English or Indonesian translation, or both, without the Arabic text. Tap **⋮** beside an ayah to bookmark or share it. In **Mushaf**, tap the page to show or hide the reading controls. Press and hold an ayah to highlight it. From the menu, bookmark it, share it, or open the panel for **Translation**, **Morphology**, and **Glossa AI**. Drag the handle up for more room or down to close the panel.

**Theme** and **App language** follow your phone by default. In **Settings → Appearance**, choose Light, Sepia, or Dark and switch between English, Arabic, and Indonesian. You can set the translation language separately.

## Three ways to use Glossa AI

*Each v1.8.6 preview shows an example in light and dark mode. Select an image to enlarge it.*

### Discover · AI Search

Open **Search**, tap **G.**, and try *patience during hardship* or *knowledge urgency*. Press **Search** to explore the closest meanings first. Tap a result to read the ayah in the Mushaf.

The AI interprets your phrase once. Your phone ranks all 6,236 ayahs using the bundled word glosses and prepares matches in batches of ten as you scroll. The count includes all qualifying results. Scrolling uses no extra AI requests. Offline searches use local word and phrase matching.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-preview.png"><img src="preview/glossa-quran-v1.8.6-preview.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. AI Search highlights matching verses for patience during hardship."></a>
</p>

### Understand · Ayah Chat

Press and hold **Al-Baqara 2:8**, tap the panel icon, and choose **Glossa AI**. Start with *What is the main message of this ayah?* or *Explain the Arabic wording.* You can edit a suggested question or write your own.

To revisit an explanation later, open **Library → Notes**. By default, Glossa saves relevant answers on your phone and groups them by ayah. You can edit a note or return to the passage from its card.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-ayah.png"><img src="preview/glossa-quran-v1.8.6-ayah.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. Ayah Chat offers two starter questions for Al-Baqara 2:8."></a>
</p>

### Reflect · Ayah of the Day

Tap **Ayah of the Day** to hear the recitation and read the translation. Open **Glossa AI** to explore the daily topic. In this **Science** example, the conversation connects **Ar-Rahmaan 55:5** with the motion of the sun and moon.

Choose one of nine topics or keep **All topics** in **Settings → Reading**. You can also turn on a daily reminder. Opening the daily ayah keeps your reading position intact.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-daily.png"><img src="preview/glossa-quran-v1.8.6-daily.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. Ayah of the Day shows a Science conversation about Ar-Rahmaan 55:5."></a>
</p>

## Read, study, and listen

| Feature | What to try |
| --- | --- |
| Navigation | Open **⋮ → Go to page**. Enter a page number to see its first surah and ayah, or choose a surah and ayah to find the page. |
| [Local search](docs/reader.md#search) | Enter `2:255`, a surah name, or Arabic text. In **Arabic** search, try `human` or `manusia` to find the corresponding Arabic words. |
| Translation | Choose English, Indonesian, or both under **⋮ → Translation language**. Compare the two translations ayah by ayah. |
| [Morphology](docs/reader.md#reading-and-morphology) | Tap a word to study its grammar. Browse 169 terms in **Full glossary** or work through seven short **Basic Arabic Language** lessons. |
| [Recitation](docs/reader.md#recitation) | Choose one of six reciters, adjust the speed, or use **⋮ → Play ayah range** to repeat a passage. |
| [Library](docs/reader.md#bookmarks) | Find bookmarked ayahs and saved notes by date or location in the Qur’an. Tap a bookmark to return to the highlighted ayah. |

As you turn pages, a brief Android toast such as **Juz 2 • Hizb 1** marks the start of a new reading section.

## Reading offline

Pages 1–3 and the full recitation of Al-Fatihah by all six reciters are included. Glossa queues the remaining pages and both translations for download over Wi-Fi.

- In **Settings → Reading → Offline Mushaf**, choose individual five-juz packs. The complete page download takes about 218 MB.
- In **Settings → Audio downloads**, save individual surahs or all 114 for your chosen reciter.
- In **Settings → Library**, choose a private folder for [automatic backup](docs/reader.md#automatic-backup). Glossa backs up changes to your bookmarks and notes daily, keeping the two latest versions on your phone.

## Choose an AI provider

Reading, local search, and grammar study work without an AI account. To connect a provider, open **Settings → Smart Assistant → Glossa AI**. Green indicates a successful request. Yellow means there is no result yet, a request failed temporarily, or a quota was reached. Red means the provider is off, not configured, or access was denied. The app restores the last result for each personal provider or signed-in Glossa account on launch. Replacing a key resets its status unless you tested the new key. Only existing requests and key tests update the indicator.

- **Personal API key** — Choose OpenAI, Anthropic, or Google. Enter your key, tap **Test key**, enable Glossa AI, and tap **Save**. You can also choose a reply language and turn off automatic note saving.
- **Glossa AI API** — The [invitation-only pilot](server/README.md#android-connection) requires a connected build. Sign in with an invited Google account. In standalone builds, this option shows **Coming soon** and search stays local.

### Tafsir and privacy

The hosted service can draw on [six tafsir works](server/README.md#private-tafsir-index) for Ayah Chat and Ayah of the Day. When an answer cites commentary, open **Sources for the last answer** in chat settings to read the excerpts. Check AI explanations against trusted sources.

When you run an online AI search, Glossa sends your search phrase to the selected provider. Chat requests can include the selected ayah, your question, and recent exchanges. Read the [privacy and usage guide](docs/reader.md#glossa-ai-for-personal-use) before connecting a provider.

## Build and test

Use Android Studio with JDK 17 and Android SDK 35. The first build needs internet access. Run the following command from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug/`. See the [build guide](docs/build.md) for optional Firebase setup and instructions for reproducing the Mushaf page packs.

## Credits

Glossa uses the QPC Hafs font from the King Fahd Glorious Quran Printing Complex and page artwork generated with [Quran.com’s tools](https://github.com/quran/quran.com-images). [AlQuran Cloud](https://alquran.cloud/api) provides the Saheeh International English translation and the Indonesian edition. [EveryAyah](https://everyayah.com/data/) hosts the recitations.

The word-by-word study materials draw on [Tanzil](https://tanzil.net/), the [Quranic Arabic Corpus](https://corpus.quran.com/download/), [MASAQ](https://doi.org/10.17632/9yvrzxktmr.6), and [SadaqaWorks](https://github.com/SadaqaWorks/Word-By-Word-Quran-Android).

Thank you to the translators, reciters, researchers, and developers who made this work possible. See [all contributors, sources, and permissions](docs/sources.md) for attribution and noncommercial restrictions.

[Full reader guide](docs/reader.md) · [Build guide](docs/build.md) · [Server documentation](server/README.md)
