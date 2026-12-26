# Glossa AI Qur'an — Discover, Understand, and Reflect on the Qur'an.

**v1.8.6 · Android 8.0+ · Kotlin and Jetpack Compose**

Read the 604-page Madinah Mushaf in Uthmani script, following the Hafs reading from Asim. Find an ayah by meaning, study its Arabic word by word, or listen to one of six reciters.

[Reader guide](docs/reader.md) · [Previews](#three-ways-to-use-glossa-ai) · [AI setup](#choose-an-ai-provider) · [Build and test](#build-and-test) · [Credits](#credits)

## Three ways to use Glossa AI

*Select a v1.8.6 preview to enlarge it. Each shows the same example in light and dark mode.*

### Discover · AI Search

Open **Search**, tap **G.**, and search for *patience during hardship*. In this example, Glossa highlights matching phrases in five ayahs. Tap **Al-Baqara 2:153** to read it in the Mushaf.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-preview.png"><img src="preview/glossa-quran-v1.8.6-preview.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. AI Search highlights five matching verses for patience during hardship."></a>
</p>

### Understand · Ayah Chat

Press and hold an ayah, tap the panel icon, then choose **Glossa AI**. For **Al-Baqara 2:8**, try asking *What is the main message of this ayah?*

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-ayah.png"><img src="preview/glossa-quran-v1.8.6-ayah.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. Ayah Chat offers two starter questions for Al-Baqara 2:8."></a>
</p>

### Reflect · Ayah of the Day

Tap **Ayah of the Day** to listen and read the translation. Choose **Glossa AI** to explore the daily topic, such as the motion of the sun and moon in **Ar-Rahmaan 55:5**.

<p align="center">
  <a href="preview/glossa-quran-v1.8.6-daily.png"><img src="preview/glossa-quran-v1.8.6-daily.png" width="680" alt="Glossa AI v1.8.6 in light and dark mode. Ayah of the Day shows a Science conversation about Ar-Rahmaan 55:5."></a>
</p>

## Read, study, and listen

- **Read** from Al-Fatihah with **Start reading**. Next time, **Continue reading** returns to your saved ayah. Use **⋮ → Go to page** to jump by page number or by surah and ayah.
- **Study** English and Indonesian translations side by side. Tap a word in **Morphology** to explore its grammar or browse the [glossary of 169 terms](docs/reader.md#reading-and-morphology).
- **Listen** to a surah, repeat a range of ayahs, or [download recitations](docs/reader.md#recitation) for offline listening.
- **Save** bookmarks and notes in **Library**. Optional [daily backups](docs/reader.md#automatic-backup) keep the two latest versions on your phone.

Pages 1–3 and Al-Fatihah audio are included. Glossa downloads the remaining pages and both translations over Wi-Fi. Manage downloads in **Settings → Reading → Offline Mushaf**.

## Choose an AI provider

Reading and local search work without an AI account. For AI features, open **Settings → Smart Assistant → Glossa AI**.

- **Personal key** — Choose OpenAI, Anthropic, or Google. Enter your key, tap **Test key**, enable Glossa AI, and tap **Save**.
- **Glossa AI API** — The [invitation-only pilot](server/README.md#android-connection) requires a connected build. In standalone builds, this option shows **Coming soon**.

Review [what Glossa shares with your provider](docs/reader.md#glossa-ai-for-personal-use) before connecting. Check AI explanations against trusted sources.

## Build and test

Use JDK 17 and Android SDK 35. The first build needs internet access. Run the following command from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

See the [build guide](docs/build.md) for Firebase setup, the debug APK, and Mushaf page packs.

## Credits

Thank you to the King Fahd Glorious Quran Printing Complex, [Quran.com](https://github.com/quran/quran.com-images), [AlQuran Cloud](https://alquran.cloud/api), [EveryAyah](https://everyayah.com/data/), and the translators, reciters, and researchers whose work supports Glossa.

See [all contributors, sources, and permissions](docs/sources.md). Some study materials carry noncommercial restrictions.
