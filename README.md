# Glossa AI Qur'an — Discover, Understand, and Reflect on the Qur'an through Prompting.

**v1.8.6 · Android 8.0+ · Kotlin and Jetpack Compose**

Read the 604-page Madinah Mushaf in Uthmani script, following the Hafs reading from Asim. Search for an ayah from memory, explore its Arabic grammar, or reflect on a daily verse. Pages 1–3 and Al-Fatihah audio for all six reciters are included. After the opening, the app queues the remaining pages and both translations over Wi-Fi. Choose individual five-juz packs in **Settings → Reading → Offline Mushaf**. You can also connect your preferred AI provider.

[Reader guide](docs/reader.md) · [AI setup](#choose-an-ai-provider) · [v1.8.6 preview](preview/glossa-quran-v1.8.6-preview.png) · [Credits](#credits) · [Build and test](#build-and-test)

A fresh launch opens with a 6.5-second ta’awudh by Mishary Al-Afasy, bundled for offline playback. Returning to the app or opening a daily notification skips the introduction.

The five-step tour covers the reader, Ayah of the Day, AI Search, Ayah Chat and Notes. Replay it from **Settings → About Glossa AI → Glossa AI tour**.

Tap **Start reading** to open Al-Fatihah 1:1. Once you open the Mushaf, **Continue reading** takes you back to your saved ayah.

## Three ways to use Glossa AI

*Select a preview to enlarge it. These interface mockups include an illustrative conversation.*

### Discover · AI Search

Tap **G.** in Search, describe an ayah in your own words and press **Search**. Try **patience during hardship** or **dunia tempat senda gurau belaka**. Glossa checks AI suggestions against the Arabic text on your device. If suggestions can’t be verified, the connection drops, or you reach your quota, Glossa looks for matches on your device. Review the results and tap a verse to open the Mushaf, even when there is only one match.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-preview.png"><img src="preview/glossa-quran-v1.8.6-preview.png" width="620" alt="AI Search showing four related verses for dunia tempat senda gurau belaka"></a>
</p>

### Understand · Ayah Chat

Long-press an ayah in the Mushaf, tap the panel icon, then choose **Glossa AI**. Ask “What is the main message of this ayah?” or choose **Explain the Arabic wording** to explore its grammar.

In Ayah Chat and Ayah of the Day, answers appear word by word when Android animations are enabled. Once the answer is complete, Glossa AI can show two follow-up questions together, one about the main message and one about the Arabic wording. If the provider reaches its output limit while writing the suggestions, Glossa can still show the completed explanation without saving a note or making a second request.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-ayah.png"><img src="preview/glossa-quran-v1.5.2-ayah.png" width="620" alt="Al-Baqara 2:8 highlighted in the Mushaf with two starter questions"></a>
</p>

### Reflect · Ayah of the Day

Choose one of nine topics or keep **All topics**. Open the daily ayah to listen, then tap **Glossa AI** to ask how the ayah relates to its topic. For example, Ar-Rahmaan 55:5 invites a question about the sun, the moon, and the patterns we observe in nature. Tap **×** to close the chat or use Android’s Back action to return to the ayah. Your place in **Continue reading** stays unchanged.

Turn on **Daily reminder** in **Settings → Reading** and choose a local time (default 05:00). Tap the notification to open the daily preview. Android may delay delivery to save battery.

<p align="center">
  <a href="preview/glossa-quran-v1.5.2-daily.png"><img src="preview/glossa-quran-v1.5.2-daily.png" width="620" alt="Example Science conversation about Ar-Rahmaan 55:5"></a>
</p>

## Read, study, and listen

- **Go to page.** In either reading tab, open **⋮ → Go to page**. Enter a page from 1 to 604 to see its first surah and ayah, or choose a surah and enter an ayah to find its page.
- **Read offline.** A circle beside the juz number marks the current section (¼, ½, ¾, or full). A brief notice such as “Juz 2 • Hizb 1” shows the current juz and section number as you read. Enable **Volume Key Navigation** in Reading settings to slide between pages with the volume buttons. Browse by surah or juz, jump to `2:255`, or search Arabic text. In **Arabic** search, terms such as `human` and `manusia` find the same verses using a built-in index of word meanings and synonyms.
- **Library → Bookmarks.** Tapping the bookmark icon closes the menu. Saved ayahs stay highlighted in the Mushaf and appear with a solid ribbon. Sort both Bookmarks and Notes by **Date added** (newest first) or **Location in Qur'an** (the default).
- **Library → Notes.** Revisit AI answers grouped by ayah. Use ⋮ to edit a note directly on its card, delete it or read the ayah. The model suggests a title and decides relevance in the same response. The app saves the answer locally without your question. Turn off **Automatically save notes** in Glossa AI settings at any time. The hosted option needs a [compatible server](server/README.md).
- **Translation** offers English, Indonesian, or both. Each offline pack includes English and Indonesian. The reader and translation search share the same files. The reader saves translations as you open each surah. Translation search and offline AI Search can use saved surahs before the full editions finish downloading.
- **Morphology** covers 77,429 word entries across all 30 juz. Tap a word or open **Full glossary** to explore 169 grammar terms. Tap the [Basic Arabic Language banner](preview/glossa-quran-v1.8.5-preview.png) above the cards for seven short offline lessons. Swipe or tap **Next** to continue and **Done** to return to the cards. Reopening the guide starts at lesson 1 of 7.
- Pull the ayah panel’s handle up for more space in any tab. In **Translation**, tap **Show Arabic**, then the speaker at the end of the ayah to listen and reveal the audio controls. **Play** continues through the surah. Select one of six reciters, repeat an ayah range, adjust listening speed, or download recitations over Wi-Fi for offline use. During range playback, **Pause** keeps your place. Reopen **Play ayah range** and tap **Stop** beside **Play range** to end it. If Wi-Fi drops, reconnect and resume to skip saved ayahs. Streaming can still use mobile data.

In **Settings → Appearance**, **Theme** and **App language** both default to **Auto**. Glossa follows the phone’s light or dark mode and uses its primary language when supported, falling back to English. You can set either option independently. Choose Light, Sepia or Dark for the theme and English, Arabic or Indonesian for the interface. The Qur’an translation stays separate. Headers, playback controls and system bars stay dark.

Under **Settings → Library**, you can back up, restore or clear bookmarks and notes separately. Clearing a list requires confirmation and keeps your backup files intact. To enable **Automatic backup**, choose a private local folder. Glossa checks your bookmarks and notes daily and saves changes to the selected folder. If you’re using Glossa when it saves a new copy, “Backup complete” appears briefly. Glossa keeps the two most recent distinct, non-empty versions of each list as plain text. Use **Restore bookmarks** or **Restore notes** to import the corresponding file. No account or internet connection is required.

## Choose an AI provider

Open **Settings → Smart Assistant → Glossa AI**. New installations default to **Glossa AI API**. Standalone builds show **Coming soon** and keep search local. The [invitation-only pilot](server/README.md) requires a Firebase build with a verified server URL. Signing in with an invited Google account activates Glossa AI API once access is confirmed.

Each pilot account has weekly limits of 250 Ayah Chat requests, 50 Ayah of the Day requests and 50 AI searches. All accounts share a service limit of 350 requests per week. Personal quotas reset on Monday at 00:00 in the device time zone used for the first request of the week. Check your balance in **Settings → Smart Assistant → Glossa AI** without spending a request. The app distinguishes personal and shared limits. If generation fails after the server reserves a request, it still counts toward the weekly limit.

To use a personal key, select a provider below, enter your key, and tap **Test key**. Turn on Glossa AI and tap **Save**. The same selection applies to all three features.

| Provider | Model | Context window (tokens) | API key |
| --- | --- | ---: | --- |
| OpenAI API | [GPT-6 Luna](https://developers.openai.com/api/docs/models/gpt-6-luna) | 1,050,000 | [OpenAI Platform](https://platform.openai.com/api-keys) |
| Anthropic API | [Claude Haiku 5.5](https://platform.claude.com/docs/en/models/haiku-5-5/overview) | 1,000,000 | [Claude Console](https://platform.claude.com/settings/keys) |
| Google API | [Gemini 3.5 Flash-Lite](https://ai.google.dev/gemini-api/docs/models/gemini-3.5-flash-lite) | 1,048,576 (input) | [Google AI Studio](https://aistudio.google.com/apikey) |

These figures show each model’s capacity. Google lists its input limit separately from its output limit. Glossa sends only the context needed for each request. **Cost Estimation** shows sample charges in USD and IDR.

### Tafsir-driven answers

For Ayah Chat and Ayah of the Day, the hosted Glossa AI API uses retrieval-augmented generation (RAG). The server ranks passages from six tafsir works for the selected ayah using keyword matches and vector similarity. These passages guide the answer, and the model draws on its own knowledge to clarify wording and give examples. Retrieval runs locally on the server, with at most one GPT call per question. If a source check fails, Glossa can still show a self-contained explanation of the ayah without attaching unverified references.

**Planned improvements** include matching passages to the question’s intent, expanding multilingual queries, and removing redundant excerpts. We plan to test multilingual embeddings and local reranking against a benchmark of answer accuracy, source relevance, latency, and token use.

### What context does Glossa AI use?

- **Ayah Chat** uses your question, up to four recent exchanges, and the Arabic text and reference of the selected ayah. It includes up to two ayahs on each side within the same surah. For example, a question about **2:22** uses **2:20–24**. Personal providers also receive available translations and word notes.
- **Tafsir sources** are described under **Tafsir references** in the main Glossa AI settings. In chat settings, expand **Sources for the last answer** to read the passages used. Personal API connections and AI Search do not use this index.
- **Explain the Arabic wording** uses the Arabic verses without translations, word meanings or chat history. Personal providers also receive grammar notes.
- **Ayah of the Day** uses the same context as Ayah Chat and starts with a question about the daily topic. Starter questions follow the selected reply language. In **Auto**, they use the app language.
- **AI Search** sends a description of up to 240 characters without chat history or verse notes. The app resolves verse references locally and reuses up to 32 cached results per provider during the session.

Each API key is encrypted separately on the device. Only the selected provider receives new AI requests.

Review the [privacy and usage notes](docs/reader.md#glossa-ai-for-personal-use) before connecting a provider. Check AI explanations against trusted sources. A matching quote confirms the passage exists. Its interpretation can still be wrong.

## Build and test

The Android application ID and namespace are `com.muttaqien.glossaquran`. This build installs alongside earlier test builds that used a different ID. Before removing the old app, export bookmarks under **Settings → Library**, restore them in the new app and verify the list. Configure personal API keys and download offline audio again on the new installation.

Use Android Studio with JDK 17 and Android SDK 35. Run `app` in Android Studio or build from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Google sign-in is optional. To build with Firebase Authentication, register the signing certificate’s SHA-1, enable Google sign-in and put the refreshed Android configuration for the Glossa project in `app/google-services.json` before Gradle sync. Keep that file local. Without it, the app builds without the Firebase SDK or Google sign-in. Firestore quota access stays on the server. For the invitation-only Jakarta pilot, save the verified service URL on one line in `glossa-api-url.local` at the project root and rebuild. Both local configuration files are ignored by Git.

Find the debug APK in `app/build/outputs/apk/debug/`.

The first build with assets needs internet access to fetch seven Al-Fatihah ayahs for each of six reciters from EveryAyah. Gradle verifies the 42 recordings against `tools/fatihah.sha256` and caches them in the Gradle user home. Review the recording permissions before distributing an APK.

### Mushaf page packs

Gradle bundles the first three pages and a pinned manifest. The reader downloads the remaining 601 pages from [GitHub Releases](https://github.com/muhamuttaqien/glossa-ai-quran/releases/tag/mushaf-2600-v1) in 20 packs (about 218 MB total). The six five-juz choices reuse these ZIPs, including any shared boundary files. Updates from the full APK also need this download. The app checks SHA-256 before saving each pack and verifies each PNG when opening it. Pages are read directly from the ZIPs in private storage.

To reproduce the release locally, run `python3 tools/mushaf_release.py build` with Python 3.10 or newer. Under `build/mushaf-delivery/`, `assets/` contains pages 1–3, the manifest, all reading maps and the other offline data. Only `release/` is intended for [GitHub Releases](https://github.com/muhamuttaqien/glossa-ai-quran/releases/tag/mushaf-2600-v1). It contains the manifest and 20 ZIP files for pages 4–604.

To verify a download against the checksum in this checkout and the original artwork, run `python3 tools/mushaf_release.py verify --directory /path/to/downloads` in the repository. Use a directory containing just those 21 files. Future artwork or map changes require a new data version.

## Credits

Thank you to the publishers, translators, reciters, researchers, and developers whose work makes Glossa AI possible.

| Feature | Sources and contributors |
| --- | --- |
| Arabic text and font | King Fahd Glorious Quran Printing Complex, [QPC Hafs v22](https://github.com/nuqayah/qpc-fonts/tree/8a4f39d563ea69c994416a1692827e38156c548d/text-mushafs/UthmanicHafs_V22) via Nuqayah. |
| Madinah Mushaf | [Quran.com’s image generator](https://github.com/quran/quran.com-images) produced all 604 pages and their ayah coordinates. Earlier versions used [Miftah Fentaw’s Quran Images](https://github.com/Miftah-Fentaw/Quran-Images). |
| Navigation | Glossa uses [Quran Touch](https://qurantouch.com/juz/) for juz boundaries and checks page references against a map adapted from [GitCreativeCode’s quran-ayah-coords](https://github.com/GitCreativeCode/quran-ayah-coords). |
| Translations and surah details | [AlQuran Cloud](https://alquran.cloud/api) provides the surah index, Saheeh International’s English translation (`en.sahih`), and the Indonesian edition (`id.indonesian`). |
| Opening | Mishary Al-Afasy, ta’awudh (6.5-second, noise-reduced MP3 supplied for Glossa). |
| Recitation | [EveryAyah](https://everyayah.com/data/) hosts recordings by Abdurrahman As-Sudais, Abu Bakr Ash-Shatri, Hani Ar-Rifai, Maher Al Muaiqly, Mishary Al-Afasy, and Saad Al-Ghamdi. |
| Morphology | Glossa’s study notes draw on [Tanzil’s Uthmani text](https://tanzil.net/), the [Quranic Arabic Corpus](https://corpus.quran.com/download/) by Kais Dukes and contributors, and [MASAQ v6](https://doi.org/10.17632/9yvrzxktmr.6) by Majdi Sawalha and colleagues. |
| Word meanings and search | Glossa adapted the Indonesian word glosses from [Sadman Samee’s SadaqaWorks project](https://github.com/SadaqaWorks/Word-By-Word-Quran-Android/tree/b56b5fa05ea061ecea3f9058e86763b3f8601dcc). |

See [Sources and permissions](docs/sources.md) for details on adaptations and licensing. Some study materials carry noncommercial restrictions.
