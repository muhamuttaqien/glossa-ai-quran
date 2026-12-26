# Build and test

Use Android Studio with JDK 17 and Android SDK 35. Run `app` in Android Studio or build from the repository root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Find the debug APK in `app/build/outputs/apk/debug/`.

The first build with assets needs internet access to fetch seven Al-Fatihah ayahs for each of six reciters from EveryAyah. Gradle verifies the 42 recordings against `tools/fatihah.sha256` and caches them in the Gradle user home. Review the recording permissions before distributing an APK.

## Optional Firebase setup

Google sign-in is optional. To build with Firebase Authentication, register the signing certificate’s SHA-1, enable Google sign-in and put the refreshed Android configuration for the Glossa project in `app/google-services.json` before Gradle sync. Keep that file local. Without it, the app builds without the Firebase SDK or Google sign-in. Firestore quota access stays on the server. For the invitation-only Jakarta pilot, save the verified service URL on one line in `glossa-api-url.local` at the project root and rebuild. Both local configuration files are ignored by Git.

See [Android connection](../server/README.md#android-connection) for the server configuration and [Access and weekly usage](../server/README.md#access-and-weekly-usage) for pilot limits.

## Upgrading from an earlier test build

The Android application ID and namespace are `com.muttaqien.glossaquran`. This build installs alongside earlier test builds that used a different ID. Before removing the old app, export bookmarks under **Settings → Library**, restore them in the new app and verify the list. Configure personal API keys and download offline audio again on the new installation.

## Mushaf page packs

Gradle bundles the first three pages and a pinned manifest. The reader downloads the remaining 601 pages from [GitHub Releases](https://github.com/muhamuttaqien/glossa-ai-quran/releases/tag/mushaf-2600-v1) in 20 packs (about 218 MB total). The six five-juz choices reuse these ZIPs, including any shared boundary files. Updates from the full APK also need this download. The app checks SHA-256 before saving each pack and verifies each PNG when opening it. Pages are read directly from the ZIPs in private storage.

To reproduce the release locally, run `python3 tools/mushaf_release.py build` with Python 3.10 or newer. Under `build/mushaf-delivery/`, `assets/` contains pages 1–3, the manifest, all reading maps and the other offline data. Only `release/` is intended for [GitHub Releases](https://github.com/muhamuttaqien/glossa-ai-quran/releases/tag/mushaf-2600-v1). It contains the manifest and 20 ZIP files for pages 4–604.

To verify a download against the checksum in this checkout and the original artwork, run `python3 tools/mushaf_release.py verify --directory /path/to/downloads` in the repository. Use a directory containing just those 21 files. Future artwork or map changes require a new data version.
