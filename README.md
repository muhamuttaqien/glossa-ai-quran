# Glossa AI - Qur'an Version (v1.5.2)

Glossa AI is an Android app for reading, listening to and studying the Qur'an. Read the 604 pages of the Madinah Mushaf in Uthmani script (Hafs from Asim), then long-press an ayah to explore its translation, Arabic grammar or recitation.

The interface supports English, Indonesian and Arabic. Choose Light, Sepia or Dark in **Settings**.

## Reading and study

- **Continue reading** returns to your place. Browse by surah, juz or bookmark. **Ayah of the Day** offers a daily verse from one of nine topics or all topics and keeps your reading position intact.
- **Translation** shows English, Indonesian or both. **Morphology** covers all 30 juz with 77,429 word entries. Tap a word to explore its grammatical terms and examples from a glossary of 169 entries.
- **Listen** plays one ayah with repeat, speed and three-second skip controls. **Play** continues through the surah. Choose a range for focused practice. Six reciters are available, with Mishary Al-Afasy selected by default.
- **Settings → Bookmarks** lets you save verse references to a text file. Restore it on another device to merge bookmarks without duplicates.

![Glossa AI - Qur'an Version (v1.5.2) — Bookmark backup and restore](preview/glossa-quran-v1.5.2-preview.png)

*Settings preview in Light and Dark. This is an interface mockup.*

## Search and offline use

Tap Search to find a surah, an Arabic phrase or a reference such as `2:255`. For English and Indonesian, choose a search mode.

| Mode | How it works |
| --- | --- |
| **Concepts** | Searches bundled word meanings offline. Linked terms such as `human` and `manusia` highlight the same Arabic words in the same verses. Synonyms outside the curated groups can return different results. |
| **Translation** | Finds words and phrases in the English and Indonesian translations. The first full search downloads and caches both editions. |

The Mushaf, Arabic text, grammar notes and concept index are available on first launch without internet. For offline listening, open **Settings → Audio downloads** and download individual surahs or all 114 for your chosen reciter.

## Optional Glossa AI

For personal use, enter your own OpenAI API key in **Settings → Glossa AI**. Choose the reply language and turn **Suggest questions** on or off. Questions and relevant verse context go to OpenAI. API usage may incur charges. Check explanations against trusted sources.

See the [reader guide](docs/reader.md) for playback, bookmark transfer, AI setup and privacy details.

## Run locally

Open the repository in Android Studio with JDK 17 and Android SDK 35. Sync Gradle, then run `app` on Android 8.0 or newer. From the command line, run the tests and build a debug APK with

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

## Sources and permissions

See [content sources, credits and build instructions](docs/sources.md) for the Mushaf artwork, Arabic text, translations, recitations and study data. Some materials carry noncommercial restrictions. Review their terms before distribution.
