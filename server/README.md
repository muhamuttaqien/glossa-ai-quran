# Glossa AI API · test service

This is the server for the Android **Glossa AI API** option. Configured Android builds support Google sign-in. The AI service stays in preview until deployment and connection to the backend. No cloud resources are created by running the tests or preparing the source directory.

## Local checks

Use Node.js 22 or newer. From the repository root, run the following commands.

```sh
node server/test.mjs
sh server/stage.sh
```

The tests use the Android edition and daily topics with simulated identity, transaction and model calls. They require no API key. The staging script prints a new temporary directory containing only the Docker build inputs and three existing Android assets. Never upload the full checkout. Retain the [source credits](../docs/sources.md).

## Firebase test setup

The test project uses Spark, Google Authentication and the default Standard Firestore database in Tokyo (`asia-northeast1`). Keep billing disabled. The Android app uses Credential Manager and Firebase Auth. The Admin SDK in `main.mjs` owns all database access. Keep the default database rules consistent with [firestore.rules](firestore.rules), including for signed-in users. No client may write a quota or grant an invitation.

For an Android test, register the signing SHA-1 for `com.muttaqien.glossaquran`, download the updated configuration to `app/google-services.json`, sync Gradle and rebuild. Check cancellation, sign-in, session restoration after restart, and sign-out under **Settings → Smart Assistant → Glossa AI → Glossa AI API**. Use a fresh configuration after changing OAuth clients. Only the debug certificate covers a local debug build. Register the release certificate separately before distributing a signed build.

To check the database rules and a concurrent last-slot reservation, run a fresh local emulator suite with JDK 21 and Node.js 22 from this directory. The test uses a demo project and rejects non-local emulator hosts. It exercises the Admin SDK and checks denied reads and writes with and without an emulator identity.

```sh
npm install --ignore-scripts --no-package-lock
npx --yes firebase-tools@14.22.0 emulators:exec --project demo-glossa --only auth,firestore "node emulator.test.mjs"
```

## Android connection

Keep `glossaApiUrl` unset while billing is disabled. The standard Firebase build supports account testing without any service traffic. After an approved deployment, verify the exact HTTPS URL of the `glossa-api` service in `asia-northeast1` against Cloud Run. Supply it at build time as `-PglossaApiUrl="$VERIFIED_URL"` or via a user-local Gradle property. The build accepts only the canonical hostname for the Firebase project number and rejects other destinations. Never put provider secrets or ID tokens into Gradle properties.

Open the main Glossa AI settings and choose Glossa AI API. A signed-in user can check the balance before enabling AI. Each settings visit reads usage without reserving a slot. Reopen the panel after a quota or duplicate error to refresh the balance. Verify access using both an invited and a non-invited test account before distribution. The Android client does not retry failed POSTs or redirect Firebase credentials.

## Access and daily usage

Send a Firebase ID token in the HTTPS `Authorization: Bearer` header. Only verified Google accounts on the invitation list can use this service. Every POST also needs a lowercase UUID in `Idempotency-Key` and a JSON body of at most 48 KiB. The app should resolve references and cached searches before calling the server.

| Route | Request | Result |
| --- | --- | --- |
| GET /v1/usage | No body | Current day, zone, feature limits, remaining counts and service cap status |
| POST /v1/search | `{"query":"patience during hardship"}` | Up to five candidate references and Arabic cues |
| POST /v1/chat | `{"ref":"2:22","question":"What is the main message?","language":"en"}` | Answer and optional follow-up questions |
| POST /v1/daily | `{"ref":"2:255","topic":"theology","question":"How does this ayah relate to theology?"}` | Answer about an ayah in the selected topic |

Chat and daily accept optional `language` (auto, en, id), `suggest` (default true), `wording` (default false), and up to four `history` entries with question and answer strings. Use the daily route throughout a daily conversation. The server reads the selected verse and up to two neighbors on either side from the same surah. The current server omits translation and morphology notes. Search results still need the reader’s Arabic cue verification before navigation.

A successful POST returns `result` and `usage`. Each account has 10 calls per route per calendar day, starting at midnight in Asia/Tokyo. Firestore records a daily count across the service and a per-account document under `glossaDays/{day}/accounts/{hashedUid}` with counts and request IDs. It stores no chat text or search phrases. Plan retention for these documents before wider testing.

The transaction reserves one slot before dispatch. Invalid input, rejected accounts, usage checks and duplicate IDs spend nothing. An upstream failure or interruption after reservation still counts because the provider may already have received the request. Never automatically retry or switch to a personal key. On 409 (duplicate) or 429 (feature or service limit), refresh usage. Handle 401 by signing in and 403 by checking the invitation. A 502 indicates a failed generation. A 503 means the service could not safely handle the request.

## Deployment checklist for later

Keep billing off during preparation. Deployment is separate and requires approval for billing and service exposure.

1. Verify [Google sign-in for Android](https://firebase.google.com/docs/auth/android/google-signin) and a dedicated default Firestore database with all mobile and web client reads and writes denied. Quota documents are server-only. The service uses [Firebase ID token verification](https://firebase.google.com/docs/auth/admin/verify-id-tokens) with revocation checks and [Firestore transactions](https://firebase.google.com/docs/firestore/manage-data/transactions).
2. Use a dedicated Cloud Run runtime identity with database data access, Firebase Auth user lookup for revocation checks, and access only to the two required secrets. Use application default credentials. Never create or package a service account key file.
3. Bind versioned [Secret Manager secrets](https://cloud.google.com/run/docs/configuring/services/secrets) as `OPENAI_API_KEY` and `INVITED_EMAILS` (comma-separated). Set a positive integer `SERVICE_DAILY_LIMIT` across all accounts. The service refuses to start without these settings. The limit controls request counts, not spending in currency.
4. Build only the directory printed by the staging script. Verify the Firebase Admin dependency and pin the resolved dependency tree before rollout. Test a private revision first. Confirm Google account denial, allowed usage, concurrency and midnight rollover against an isolated database. Review ingress and abuse controls before allowing Android traffic.
5. Enable the Android integration only after testing sign-in, sign-out, quota display, local cache scope per account and error handling. Review the data notice before sending any real prompts. The service sends study inputs to OpenAI with `store: false`.
