# Glossa AI API · test service

This is the server for the Android **Glossa AI API** option. Configured Android builds support Google sign-in. The Jakarta pilot requires an invited Google account. Standalone and sign-in-only builds keep the preview. No cloud resources are created by running the tests or preparing the source directory.

## Local checks

Use Node.js 22.13 or newer with built-in SQLite. From the repository root, run the following commands.

```sh
node server/test.mjs
node server/prepare.test.mjs
node server/prepare.mjs
```

The tests use the Android edition and daily topics with simulated identity, transaction and model calls. They require no API key. The default preparation command checks the public smoke-test files. A private index is required to preview a deployment plan. It never calls Google Cloud or OpenAI. Never upload the full checkout. Retain the [source credits](../docs/sources.md).

## Private tafsir index

Use the reviewed internal research database only in an approved environment. Its six works are Ibn Kathir, Al-Tahrir wa Al-Tanwir, Al-Baghawi, Al-Tabari, Al-Razi and Al-Bahr Al-Muhit. The importer pins the input digest, verifies SQLite integrity and reads the audited `retrieval` view for all 6,236 ayahs. Never commit the database, any excerpts, the generated index or a private bundle. Confirm rights for hosting, provider processing and excerpt display before deployment or distribution.

From the repository root, set `SOURCE` to the path of the extracted private SQLite file. Choose a new output name for each rebuild. Keep the previous working index until validation succeeds.

```sh
mkdir -p -m 700 server/private
export GLOSSA_TAFSIR_INDEX="$PWD/server/private/tafsir.sqlite"
node server/build-tafsir.mjs "$SOURCE" "$GLOSSA_TAFSIR_INDEX"
node server/check-tafsir.mjs "$SOURCE" "$GLOSSA_TAFSIR_INDEX"
node server/prepare.mjs
```

The local check compares 37,416 mappings and 84 editorial decisions, checks selected excerpts against their exact source offsets, and exercises sample multilingual queries. It does not send text to an external service. Recheck the source and review changes before accepting a new digest.

At runtime the server narrows candidates to the selected ayah, applies author filters and audit decisions, then ranks sections using token overlap and cosine similarity. For the built-in main-message prompts, the query uses the selected Arabic verse so generic words in the question do not dominate the ranking. The 256-dimensional signed vectors come from random indexing over aligned Arabic, English and Indonesian word notes. This lightweight signal can miss synonyms. Requests normally include up to three works within 1,800 UTF-16 units of commentary. Comparisons can use six within 3,400. A split passage can contribute two excerpts. Recent history is limited to whole pairs within 2,400 units.

The server numbers short passages of commentary and keeps Qur’an quotations as context. The model selects supporting passage keys for each claim in one response with optional reflection, note metadata and suggestions. The server verifies the exact Arabic spans against the index and rejects unknown keys or mismatched recognized authors. The model uses the excerpts as context for one connected explanation. Tafsir guides the main answer. The model can develop the explanation with its own knowledge. Paragraphs based on the wording, context or general knowledge alone carry no source keys. A recognized author named in a paragraph must be supported by a key from that work. Android checks the reference IDs in the v1 response, removes the labels before display, history and note creation, and makes the original excerpts available in chat settings. Offsets refer to UTF-16 positions within the audited reading at the evidence anchor. These checks cannot determine whether a passage entails the claim. Review a sample of answers with a qualified reader before widening access.

## Firebase test setup

The Cloud Run test service targets Jakarta (`asia-southeast2`). The existing default Standard Firestore database stays in Tokyo (`asia-northeast1`). Allow for cross-region latency and data transfer costs when testing. The shared service limit resets on Monday at 00:00 Tokyo time. Firebase sign-in testing works on Spark. Cloud Run requires a linked billing account and Blaze.

The Android app uses Credential Manager and Firebase Auth. The Admin SDK in `main.mjs` owns all database access. Keep the default database rules consistent with [firestore.rules](firestore.rules), including for signed-in users. No client may write a quota or grant an invitation.

For an Android test, register the signing SHA-1 for `com.muttaqien.glossaquran`, download the updated configuration to `app/google-services.json`, sync Gradle and rebuild. Check cancellation, sign-in, session restoration after restart, and sign-out under **Settings → Smart Assistant → Glossa AI → Glossa AI API**. Use a fresh configuration after changing OAuth clients. Only the debug certificate covers a local debug build. Register the release certificate separately before distributing a signed build.

To check the database rules and a concurrent last-slot reservation, run a fresh local emulator suite with JDK 21 and Node.js 22 from this directory. The test uses a demo project and rejects non-local emulator hosts. It exercises the Admin SDK and checks denied reads and writes with and without an emulator identity.

```sh
npm install --ignore-scripts --no-package-lock
npx --yes firebase-tools@14.22.0 emulators:exec --project demo-glossa --only auth,firestore "node emulator.test.mjs"
```

## Android connection

Keep `glossaApiUrl` unset while billing is disabled. The standard Firebase build supports account testing without any service traffic. After an approved deployment, verify the exact HTTPS URL of the `glossa-api` service in `asia-southeast2` against Cloud Run. For Android Studio, put the verified HTTPS URL alone in `glossa-api-url.local` at the repository root, sync Gradle and rebuild. The Gradle property `-PglossaApiUrl="$VERIFIED_URL"` takes precedence. An explicit empty property disables the connection. The build accepts only the canonical hostname for the Firebase project number and rejects other destinations. Never put provider secrets or ID tokens into Gradle properties.

Open the main Glossa AI settings and choose Glossa AI API. After an interactive Google sign-in the app checks the invitation via the usage endpoint, then activates the hosted provider. Restoring the same session respects a manual Off setting. Checking usage does not reserve a slot. Reopen the panel after a quota or duplicate error to refresh the balance. Verify access using both an invited and a non-invited test account before distribution. The Android client does not retry failed POSTs or redirect Firebase credentials.

## Access and weekly usage

Send a Firebase ID token in the HTTPS `Authorization: Bearer` header. Only verified Google accounts on the invitation list can use this service. Every POST also needs a lowercase UUID in `Idempotency-Key` and a JSON body of at most 48 KiB. The app should resolve references and cached searches before calling the server.

| Route | Request | Result |
| --- | --- | --- |
| GET /v1/usage | No body | Week start (Monday), zone, feature limits, remaining counts and service cap status |
| POST /v1/search | `{"query":"patience during hardship"}` | Search intent and concept groups for supported clients, or references and cues for legacy clients |
| POST /v1/chat | `{"ref":"2:22","question":"What is the main message?","language":"en"}` | Answer and optional follow-up questions |
| POST /v1/daily | `{"ref":"2:255","topic":"theology","question":"How does this ayah relate to theology?"}` | Answer about an ayah in the selected topic |

Android sends `X-Glossa-Search: concepts-v1` for hybrid search. The response under `result` contains `intent`, `primary_concepts`, `secondary_concepts` and `related_concepts`. Each group contains at most six short phrases. The phone ranks and highlights the results locally, so the number of ayahs has no effect on the request count. Clients without this header retain the original response with up to five references and Arabic cues. Deploy the updated server to enable concept mode for Glossa AI API.

Chat and daily accept optional `language` (auto, en, id), `suggest` (default true), `wording` (default false), and up to four `history` entries with question and answer strings. Use the daily route throughout a daily conversation. The server reads the selected verse and up to two neighbors on either side from the same surah. The current server omits translation and morphology notes. Search results still need the reader’s Arabic cue verification before navigation.

Chat and daily results include a boolean `save_as_note` and a short `note_title` in the same model response, independent of follow-up suggestions. With suggestions enabled, the model supplies two named questions in that same call. The v1 response orders them in `follow_ups` by main message, then Arabic wording. The server does not persist notes. Older clients ignore the extra fields. New clients skip automatic saving when talking to older server revisions. No change to the search schema or quota policy is required.

The v1 field `grounding: "tafsir"` indicates that there are verified source labels to strip. A response containing any independent explanation also includes `supplemented: true`. If no passage is cited, the server omits `grounding` and returns an empty `references` array for compatibility with existing clients. If retrieval fails at runtime or yields no usable passages, the model can still answer from the selected verse, nearby verses and general knowledge. Public smoke builds without an index keep Chat and Daily disabled. Search remains independent.

The first paragraph answers the question independently. If a reflection fails validation or the model reaches its output limit while writing optional fields, the server can keep the complete explanation and its verified references. If the supporting paragraphs are incomplete or fail attribution checks, only a separately validated opening can be returned. Recovered replies omit suggestions and disable note saving. The server never recovers text from a refusal or content filter. Provider failures and replies with no usable text still return HTTP 502. There is no automatic second call.

First-turn answers may be reused by the same account for 15 minutes (32 entries per process). Cache hits skip reservation. A generated response counts once regardless of how many passages it uses.

A successful POST returns `result` and `usage`. Each account gets 250 chat, 50 daily reflection and 50 search requests per local calendar week. Android sends the device time zone in `X-Time-Zone` on usage checks and requests. The server uses its own clock. The first reservation fixes the account zone until Monday at 00:00 there, across devices. Missing or unsupported zones default to Asia/Tokyo. The weekly rollout starts with fresh counters and leaves earlier daily records untouched.

Firestore stores the active week, zone, counts and request IDs in `glossaAccounts/{hashedUid}`. A separate counter in `glossaWeeks/{week}` enforces the service-wide cap on the Tokyo calendar, with no daily cap. It stores no chat text or search phrases. Plan retention for these documents before wider testing.

The transaction reserves one slot before dispatch. Invalid input, rejected accounts, usage checks and duplicate IDs spend nothing. An upstream failure or interruption after reservation still counts because the provider may already have received the request. Never automatically retry or switch to a personal key. On 409 (duplicate) or 429 (feature or service limit), refresh usage. Handle 401 by signing in and 403 by checking the invitation. A 502 indicates a failed generation. The server logs a `generation_failed` event with the feature, failure stage and optional upstream HTTP status. This event excludes account identifiers, prompts, responses and exception text. A 503 means the service could not safely handle the request.

## Prepare a locked source bundle

The Firebase checks workflow builds an image locally on a GitHub runner and checks that an unsigned usage request returns HTTP 401 with networking disabled. The runner uses synthetic credentials and no private tafsir index. It does not publish the server bundle or deploy it. Prepare a separate locked bundle locally for an approved deployment. Rebuilding from a new lock can change transitive versions.

To produce a fresh bundle locally, use Node.js 22.13 or newer with public npm registry access and the validated private index above. Review the dependency lock before using it. From the repository root, run these commands.

```sh
(cd server && npm install --package-lock-only --ignore-scripts --no-audit --no-fund)
: "${GLOSSA_TAFSIR_INDEX:?Set the absolute path of the validated index}"
export GLOSSA_TAFSIR_INDEX
sh server/stage.sh
```

The last command prints a temporary directory. The staging script accepts only the listed service files, a matching lock and three reader assets plus the opt-in private index. Keep the temporary directory and build artifacts private. The image includes the index. The Dockerfile uses `npm ci`. Build and smoke test any new bundle before use.

## Initial deployment checklist

Keep billing off during preparation. Deployment is separate and requires approval for billing and service exposure.

1. Verify [Google sign-in for Android](https://firebase.google.com/docs/auth/android/google-signin) and a dedicated default Firestore database with all mobile and web client reads and writes denied. Quota documents are server-only. The service uses [Firebase ID token verification](https://firebase.google.com/docs/auth/admin/verify-id-tokens) with revocation checks and [Firestore transactions](https://firebase.google.com/docs/firestore/manage-data/transactions).
2. Use separate accounts in the Glossa project. Grant `glossa-api-build` Cloud Run Builder for source builds and no secret access. Give `glossa-api-runtime` database access for quota transactions, Firebase Auth user lookup for revocation checks and Secret Manager Secret Accessor on the two specific secrets only. Use application default credentials. Never create or package a service account key file.
3. Create version 1 of `glossa-openai-key` and `glossa-invited-emails` directly in Secret Manager. Start with only the approved tester. Bind versioned [Secret Manager secrets](https://cloud.google.com/run/docs/configuring/services/secrets) as `OPENAI_API_KEY` and `INVITED_EMAILS` (comma-separated). The test plan sets `SERVICE_WEEKLY_LIMIT=350` across all accounts, with a maximum of one instance and zero idle minimum. Configure billing alerts separately. The service refuses to start without these settings. The limit controls request counts, not spending in currency.
4. After billing approval and infrastructure setup, run `node server/prepare.mjs --check-cloud` with a signed-in gcloud CLI. It reads billing, enabled services, database, service identities, secret version metadata and existing services. It stops on missing prerequisites or denied metadata access. It does not test effective runtime permissions or inspect secret contents. Review IAM and the generated command manually. Run the command only with separate deployment approval, from the verified bundle directory. Test a private revision first. Confirm Google account denial, allowed usage, concurrency and Monday rollover against an isolated database. Review ingress and abuse controls before allowing Android traffic.
5. The first revision requires Cloud Run IAM authentication. A Firebase token alone cannot pass that gate. Before enabling direct Android access, separately approve the internet-facing endpoint, retain the Firebase token and invitation checks, and verify an unsigned request still gets HTTP 401. Enable the Android integration only after testing sign-in, sign-out, quota display, local cache scope per account and error handling. Review the data notice before sending any real prompts. The service sends study inputs to OpenAI with `store: false`.
