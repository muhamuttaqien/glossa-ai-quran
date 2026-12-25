# Glossa AI Qur'an — Discover, Understand, and Reflect on the Qur'an through Prompting.

**v1.5.3 · Android 8.0+ · Kotlin and Jetpack Compose**

Read the 604-page Madinah Mushaf in Uthmani script, following the Hafs reading from Asim. Search for an ayah from memory, explore its Arabic grammar, or reflect on a daily verse. The reader works offline. You can also connect your preferred AI provider.

[Reader guide](docs/reader.md) · [AI setup](#choose-an-ai-provider) · [v1.5.3 preview](preview/glossa-quran-v1.5.3-preview.png) · [Credits](#credits) · [Build and test](#build-and-test)

A fresh launch opens with a 6.5-second ta’awudh by Mishary Al-Afasy, bundled for offline playback. Returning to the app or opening a daily notification skips the introduction.

A short, skippable tour introduces Ayah of the Day, AI Search and Ayah Chat. Replay it from **Settings → About Glossa AI → Glossa AI tour**.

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

Turn on **Daily reminder** in **Settings → Reading** and choose a local time (default 05:00). Tap the notification to open the daily preview. Android may delay delivery to save battery.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-daily.png"><img src="preview/glossa-quran-v1.5.2-daily.png" width="620" alt="Example Science conversation about Ar-Rahmaan 55:5 with three follow-up questions"></a>
</p>

## Read, study, and listen

- **Read offline.** A circle beside the juz number marks the current section (¼, ½, ¾, or full). Enable **Volume Key Navigation** in Reading settings to turn pages with the volume buttons. Browse by surah or juz, jump to `2:255`, or search Arabic text. In **Arabic** search, terms such as `human` and `manusia` find the same verses using a built-in index of word meanings and synonyms.
- **Bookmarks.** Saved ayahs appear in Mushaf order with a white ribbon. Tap a row to open the highlighted ayah.
- **Translation** offers English, Indonesian, or both. The first full translation search downloads and caches both editions.
- **Morphology** covers 77,429 word entries across all 30 juz. Tap a word to explore grammar notes and examples from a glossary of 169 terms.
- **Listen** plays one ayah. **Play** continues through the surah. Select one of six reciters, repeat an ayah range, adjust listening speed, or download recitations over Wi-Fi for offline use. If Wi-Fi drops, reconnect and resume to skip saved ayahs. Streaming can still use mobile data.

Choose English, Indonesian, or Arabic for the interface. Home and search stay dark. Choose Light, Sepia, or Dark for reading and settings. Back up or restore saved ayahs under **Settings → Bookmarks**.

## Choose an AI provider

Open **Settings → Smart Assistant → Glossa AI**. Standard offline builds start with **Glossa AI API** marked **Coming soon**. It previews weekly quotas of 250 requests for Ayah Chat, 50 for Ayah of the Day, and 50 for AI Search. This option keeps search local and sends no AI requests. Existing users keep their provider selection. In Firebase test builds you can sign in with Google or sign out here. Signing in alone does not enable AI requests. A connected test build also requires a verified server URL, an invitation and explicit activation in Settings. See the [test service and quota policy](server/README.md). The [Cloud Run preparation checks](server/README.md#prepare-a-locked-source-bundle) build a test bundle without deploying it. The pilot targets Jakarta for Cloud Run and keeps the quota database in Tokyo.

With **Glossa AI API** selected, open Glossa AI settings from an ayah or **Ayah of the Day** to check the same weekly limits shown in the main settings. Signed-in pilot users can see how many requests remain for each feature. Personal quotas reset on Monday at 00:00 in the device time zone used for the first request of the week. Checking the balance uses no AI quota.

To use a personal key, select a provider below, enter your key, and tap **Test key**. Turn on Glossa AI and tap **Save**. The same selection applies to all three features.

| Provider | Model | Context window (tokens) | API key |
| --- | --- | ---: | --- |
| OpenAI API | [GPT-6 Luna](https://developers.openai.com/api/docs/models/gpt-6-luna) | 1,050,000 | [OpenAI Platform](https://platform.openai.com/api-keys) |
| Anthropic API | [Claude Haiku 5.5](https://platform.claude.com/docs/en/models/haiku-5-5/overview) | 1,000,000 | [Claude Console](https://platform.claude.com/settings/keys) |
| Google API | [Gemini 3.5 Flash-Lite](https://ai.google.dev/gemini-api/docs/models/gemini-3.5-flash-lite) | 1,048,576 (input) | [Google AI Studio](https://aistudio.google.com/apikey) |

These figures show each model’s capacity. Google lists its input limit separately from its output limit. Glossa sends only the context needed for each request. **Cost Estimation** shows sample charges in USD and IDR.

### What context does Glossa AI use?

- **Ayah Chat** focuses on the selected ayah. It includes your question, the ayah’s Arabic text and reference, available translations and word notes, and up to four recent exchanges that match the reply language. It also includes the Arabic text and references of up to two ayahs before and two after, within the same surah. For example, a question about **2:22** uses **2:20–24**.
- **Explain the Arabic wording** keeps the Arabic verses and grammar notes while omitting translations, word meanings, and chat history.
- **Ayah of the Day** uses the same context as Ayah Chat and starts with a question about the daily topic.
- **AI Search** sends a description of up to 240 characters without chat history or verse notes. The app resolves verse references locally and reuses up to 32 cached results per provider during the session.

Each API key is encrypted separately on the device. Only the selected provider receives new AI requests.

Review the [privacy and usage notes](docs/reader.md#glossa-ai-for-personal-use) before connecting a provider. Check AI explanations against trusted sources.

## Build and test

The Android application ID and namespace are `com.muttaqien.glossaquran`. This build installs alongside earlier test builds that used a different ID. Before removing the old app, export bookmarks under **Settings → Bookmarks**, restore them in the new app and verify the list. Configure personal API keys and download offline audio again on the new installation.

Use Android Studio with JDK 17 and Android SDK 35. Run `app` in Android Studio or build from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Google sign-in is optional. To build with Firebase Authentication, register the signing certificate’s SHA-1, enable Google sign-in and put the refreshed Android configuration for the Glossa project in `app/google-services.json` before Gradle sync. Keep that file local. Without it, the app builds without the Firebase SDK or Google sign-in. Firestore quota access stays on the server. For the invitation-only Jakarta pilot, save the verified service URL on one line in `glossa-api-url.local` at the project root and rebuild. Both local configuration files are ignored by Git.

Find the debug APK in `app/build/outputs/apk/debug/`.

## Credits

Thank you to the publishers, translators, reciters, researchers, and developers whose work makes Glossa AI possible.

| Feature | Sources and contributors |
| --- | --- |
| Arabic text and font | King Fahd Glorious Quran Printing Complex, [QPC Hafs v22](https://github.com/nuqayah/qpc-fonts/tree/8a4f39d563ea69c994416a1692827e38156c548d/text-mushafs/UthmanicHafs_V22) via Nuqayah. |
| Madinah Mushaf | [Quran.com’s image generator](https://github.com/quran/quran.com-images) produced all 604 pages and their ayah coordinates. Earlier versions used [Miftah Fentaw’s Quran Images](https://github.com/Miftah-Fentaw/Quran-Images). |
| Navigation | Glossa uses [Quran Touch](https://qurantouch.com/juz/) for juz boundaries and checks page references against a map adapted from [GitCreativeCode’s quran-ayah-coords](https://github.com/GitCreativeCode/quran-ayah-coords). |
| Translations and surah details | [AlQuran Cloud](https://alquran.cloud/api) provides the surah index, Saheeh International’s English translation (`en.sahih`), and the Indonesian edition (`id.indonesian`). |
| Opening | Mishary Al-Afasy, ta’awudh (6.5-second MP3 supplied for Glossa). |
| Recitation | [EveryAyah](https://everyayah.com/data/) hosts recordings by Abdurrahman As-Sudais, Abu Bakr Ash-Shatri, Hani Ar-Rifai, Maher Al Muaiqly, Mishary Al-Afasy, and Saad Al-Ghamdi. |
| Morphology | Glossa’s study notes draw on [Tanzil’s Uthmani text](https://tanzil.net/), the [Quranic Arabic Corpus](https://corpus.quran.com/download/) by Kais Dukes and contributors, and [MASAQ v6](https://doi.org/10.17632/9yvrzxktmr.6) by Majdi Sawalha and colleagues. |
| Word meanings and search | Glossa adapted the Indonesian word glosses from [Sadman Samee’s SadaqaWorks project](https://github.com/SadaqaWorks/Word-By-Word-Quran-Android/tree/b56b5fa05ea061ecea3f9058e86763b3f8601dcc). |

See [Sources and permissions](docs/sources.md) for details on adaptations and licensing. Some study materials carry noncommercial restrictions.
