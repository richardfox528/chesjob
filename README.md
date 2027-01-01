<div align="center">
  <img src="docs/assets/app-icon.png" alt="ChesJob - Job Application Assistant app icon" width="152" height="152" />
  <h1>ChesJob - Job Application Assistant</h1>
  <p><strong>Find jobs. Capture posts. Organize CVs. Apply on your terms.</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+" />
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
    <img src="https://img.shields.io/badge/Storage-Encrypted%20SQLite-003B57?logo=sqlite&logoColor=white" alt="Encrypted SQLite storage" />
  </p>
  <p>
    <img src="https://img.shields.io/badge/Data-Local--first-232732?labelColor=C67228" alt="Local-first data" />
    <img src="https://img.shields.io/badge/Applications-Human%20confirmed-232732?labelColor=C67228" alt="Applications require human confirmation" />
  </p>
</div>

ChesJob is a local-first Android application for finding remote job listings,
capturing job posts, organizing CVs, and drafting application emails and
messages with Groq. The Android app embeds its Kotlin backend and encrypted
SQLite storage, so everything runs on the device with no separate server or
cloud mirror. ChesJob never submits job-board forms automatically and does not
send applications without explicit manual confirmation.

---

## Project Structure

- `android/`: the Kotlin Android Studio project, Gradle wrapper, and app
  sources.
- `android/app/src/main/java/com/rich/chester_app/backend/`: embedded Kotlin
  backend, including encrypted SQLite repositories, job-provider clients,
  Groq and SMTP providers, scheduling, and validation.
- `android/app/src/main/java/com/rich/chester_app/ui/`: Jetpack Compose screens
  and view-model workflows.
- `android/app/src/main/res/`: English and Spanish UI strings and Android
  resources.
- `docs/`: documentation assets.
- Root Markdown files: README, contributing guide, policies, security policy,
  changelog, and license notices.

## Architecture

```mermaid
flowchart LR
  subgraph Android["Android app (Kotlin + Compose)"]
    UI[Screens and ViewModel]
    Capture[Accessibility capture and form filling<br/>+ on-device OCR: ML Kit + OpenCV]
    LocalCache[(Encrypted local cache<br/>+ pending operations)]
    Embedded[Embedded Kotlin backend<br/>services, scheduler, providers]
    BackendDb[(Encrypted SQLite databases<br/>vacancies, search, send history)]
    KeyStore[Android Keystore<br/>config + data encryption keys]
    UI <--> LocalCache
    UI --- Capture
    UI <--> Embedded
    Embedded <--> BackendDb
    LocalCache --- KeyStore
    BackendDb --- KeyStore
  end

  Embedded -->|public listings / drafts| External[(Public job APIs,\nGroq, Gmail SMTP)]
```

The embedded backend is single-device and uses SQLite with WAL mode. It
provides the app's data access, scheduling, provider integration, validation,
and encryption; no network API is exposed by the app. Users configure the
credentials they need in the app, and the configuration is stored encrypted
with Android Keystore.

> **Legacy naming:** the Android package (`com.rich.chester_app`) and stored
> cryptographic identifiers such as `chester-local-data-at-rest-v1` and the
> `enc:v1:` ciphertext prefix keep their original names for compatibility with
> existing device data. Do not rename them without a data migration.

The backend ships predefined roles (full stack, backend, frontend, data
analysis, software development, and other professions) with aliases for legacy
role values such as `frontend`, `data`, and `software`. Users can also create
custom roles for real professions. Every role has search queries, keywords,
and aliases used by search and extraction.

CV PDFs live only on the Android device in app-private storage, organized in a
folder per role, and are imported with the system file picker. The local
backend stores CV metadata only (role, language, filename, tags, device path,
checksum, and a short summary). During import, a short excerpt from the first
page is extracted on the device and sent to Groq to detect the CV language;
that excerpt and the CV metadata are also shared with Groq to choose the
applicable CV. When automatic form filling is used, up to 6,000 characters of
text extracted from the saved CV are sent to Groq with the form question, job
title, and company to generate answers; the full PDF is never sent to Groq.
When the user explicitly confirms an email send, the app reads the validated
PDF from the device and attaches it transiently without writing it to another
location.

## Setup

### Requirements

- Android Studio with the Android SDK 37.1 platform and build tools.
- JDK 17 or later.
- A device or emulator running Android 10 (API 29) or later.

Open `android/` in Android Studio, or build from PowerShell with the Gradle
wrapper:

```powershell
Set-Location android
.\gradlew.bat :app:assembleDebug --console=plain
```

### In-app configuration

On first launch, the app opens its configuration screen. Enter only the
credentials you want to enable and save:

- **Groq API key**: enables vacancy extraction, CV language detection, CV
  selection, draft generation, and form answers. The key is stored encrypted
  on the device and is never bundled in the APK.
- **Gmail SMTP**: enable 2-Step Verification, create a Gmail app password, and
  enter the Gmail address and app password to enable email delivery.
- **Adzuna (optional)**: enter both the App ID and App Key to enable Adzuna.
  Leave them empty to keep Adzuna disabled.

Remotive, Arbeitnow, Remote OK, Himalayas, Jobicy, and Get on Board work
without credentials. Email delivery and AI features remain disabled until their
credentials are configured. All settings can be updated later from **Settings >
Embedded backend configuration**.

## Features and On-Device Workflows

Turn capture on in the app and open Accessibility settings using the button
provided there. Android 13 and later requests notification permission before
opening system settings. A persistent notification indicates when the
accessibility service is connected. The service reads the visible screen for
capture only when its floating button is tapped. Groq extracts the vacancy
fields and the embedded backend saves them to encrypted SQLite as
`pending_review`; raw screen text is not stored. Review the saved data and
complete any external application yourself. Capturing never sends email or
submits a website form.

While the service is enabled, it also inspects window change events to detect
employment application forms (full-page, step-by-step, and mixed forms such as
employer questions inside a wizard). When a form is detected, long-press the
floating capture button to reveal the **Fill form** action next to the
turn-off action. Tapping **Fill form** opens a preview of the detected fields;
filling starts only after you confirm it. The app uses the active saved CV and
its extracted text, matches common profile fields (name, email, phone, links,
location), and asks Groq configured in the app for answers to open, numeric,
or multiple-choice questions, following the language of the question and
leaving unrecognized questions for manual completion. Fields are filled with
natural delays, the page is scrolled if needed, and **Next** or **Continue**
steps advance only when no field requires manual attention. The app never
presses the final submit button, never solves CAPTCHAs, and never automates
login or account creation. An ongoing notification and overlay show progress
and offer **Cancel**; cancelling stops immediately and saves partial progress.
Filling is limited to 15 forms per day, and filled fields, pending items, and
current progress are recorded in a local encrypted log. CAPTCHA, file upload,
password, checkbox, and unclassified fields are left empty for you.

In the **Capture** screen, you can also choose or share a job-post image; ML
Kit reads it locally, and the recognized text can be reviewed before it is sent
through the existing text-only extraction flow. The app tries the original
image, then OpenCV contrast and adaptive-threshold preprocessing with ML Kit;
sparse results are retried on overlapping tiles. Images remain on-device. The
floating capture button reads accessible screen text and, when needed on
Android 11 and later, takes a single screenshot only on that tap to run
on-device OCR for image posts or posts without a visible email. On Android 10,
the app requests a one-time screen capture permission in the app and captures a
single frame on that tap through a temporary foreground service.
The screenshot is processed locally and is not stored or uploaded. On-device
OCR uses OpenCV pixel preprocessing (contrast enhancement, sharpening,
adaptive and Otsu thresholding, upscaling, and contour-based text-region
detection) and tries multiple full-image, band, quadrant, and detected
text-block passes before choosing the best result. Feed navigation, reaction,
and footer chrome are trimmed so only the published post text reaches the
Capture screen for review.

The floating camera button starts at the lower-right while capture is enabled.
Drag it to reposition it; its location is saved across restarts and adjusted to
the current screen size. It stays hidden while the phone is locked. Long-press
it to reveal the turn-off action and, when an application form is detected, the
form-fill action; tap outside the expanded control to dismiss them.
The service notification also has a **Stop capture** action. These actions
disable capture and remove the floating button; Android keeps the accessibility
service connected until it is turned off in system Accessibility settings.

The vacancy list can be filtered by review status, completeness, and valid
email, and sorted by capture date. Each capture shows completeness and missing
fields. Open a vacancy to inspect its captured fields, edit incomplete captures
(role, company, position, description, language, email, subject, and URLs), or
permanently delete a captured record after confirmation. Sent vacancies are
read-only.

Open the **CV library** from the **Settings** tab. Import a PDF with the system
picker and choose the role; the CV language (Spanish or English) is detected
automatically from a short excerpt of the first page without a manual language
selector. Only one Spanish CV and one English CV are allowed: uploading a file
with the same checksum or a language that is already saved is rejected until the
existing CV is deleted. A short excerpt is rendered from the first page
with Android `PdfRenderer` and on-device ML Kit text recognition, then the
backend analyzes it with Groq when configured (falling back to local language
signals offline) and builds tags and a short summary. The full PDF is never
sent to Groq. The app stores a local copy under app storage
in a folder named after the CV role, records a normalized
`CV_<role>_<language>.pdf` metadata filename and its SHA-256 checksum, and
saves the metadata in the encrypted local database. Existing flat device copies
are migrated into role folders on load. Every CV import, metadata save,
preview, and email attachment is validated as a plain PDF: files must start
with a supported PDF header, end with `%%EOF`, stay within 10 MB, and contain
no JavaScript, launch/auto/submit actions, embedded files, XFA forms, or
encryption. Rejected files are never stored, rendered, or attached. The library
shows whether each CV PDF is on the device, and each card includes a PDF
preview that opens an in-app multi-page viewer for local device files.

The **Search** tab queries public listings from the configured providers using
the roles stored in the local backend, including custom roles. Its role menu
can create a custom role for a real profession with display names, search
query, keywords, and aliases. It filters by role, remote/on-site status,
provider location, employment type, keywords, and explicit English
requirements. The location choices come from listings returned for the selected
role and query; country filtering does not cause providers to search a new
country. Adzuna, when enabled, is limited to the country selected in the app
configuration. Search results can be added individually to the review queue.

The **Search** tab also has a **Saved searches** section next to the search
form for user-defined searches with a required role, a strict 2-8 hour
interval, and provider-supported filters (role, keywords, workplace, location,
employment type, English exclusion, and result limit). Saving a search from the
search form keeps you in **Search** and opens the saved list. Each saved search
can run automatically or be paused, edited, deleted, run manually, or opened in
a results and run-history dialog with matching vacancies; manual runs open
their stored results. Enabled saved searches run while the app is active and
the embedded backend scheduler is running. Running a search now or generating
drafts requires the corresponding provider or Groq credentials.

The **Manage** tab is limited to reviewing online applications and email
applications: it lets you review online-application drafts, edit and save them,
open the listing, and record a completed or dismissed status. It never submits
an external application form automatically. The email section lists vacancies with a
published contact, lets you edit the generated email, shows which CV Groq
selected with its reason and confidence, and lets you override the selection
from the CV library. Before delivery, the app revalidates the selected device
CV PDF and attaches it transiently with the confirmation. It requires the exact
per-vacancy `SEND <vacancy_id>` confirmation before delivery. If the selected CV
PDF is missing on the device, sending is disabled with a clear warning. A
recorded attempt cannot be retried; daily and per-minute limits are enforced
locally.

The app keeps an encrypted local UI cache in
`databases/job_assistant_local.db` so vacancies, email vacancies, the review
queue, roles, CV metadata, the last public search, and saved searches/run
history remain readable across launches and transient local failures. Safe
manual edits are stored locally and queued for the embedded backend when it is
temporarily unavailable. Settings shows local storage status, pending changes,
the last refresh time, and a manual refresh action with progress.

## Local Storage and Security

All data stays on the user's device in app-private storage:

- `files/backend_data/vacancies.sqlite3`: vacancies, custom roles, and CV
  metadata.
- `files/backend_data/search_results.sqlite3`: discovered listings, provider
  cache, the review queue, saved searches, and run history.
- `files/backend_data/applications.sqlite3`: email send-attempt history,
  rate limits, and per-day/per-minute enforcement.
- `databases/job_assistant_local.db`: encrypted local UI cache and pending
  operations.
- App-private CV PDF copies organized by role.
- `files/form_fill_log.json`: encrypted local form-fill log, plus an encrypted
  daily form counter in app-private preferences.
- App preferences for theme, language, capture settings, and the encrypted
  backend configuration.

Sensitive text columns are encrypted with AES-256-GCM using keys wrapped by
Android Keystore, and the encryption keyring rotates automatically with
in-place re-encryption of the local databases. IDs, roles, languages, statuses,
timestamps, scores, and flags remain plaintext so filters and uniqueness checks
continue to work. Android backup is disabled for app data.

Groq credentials, Gmail SMTP credentials, and optional Adzuna credentials are
stored only in encrypted preferences backed by Android Keystore. Never share
those credentials or commit them to the repository. The app disallows cleartext
HTTP traffic and connects to external services over HTTPS.

Email delivery requires the exact per-vacancy `SEND <vacancy_id>` confirmation
and a validated plain PDF attachment. Search results can be added to the local
review queue and draft messages can be prepared. Automatic form filling only
pre-fills fields after a confirmed preview and never presses the final submit
button or marks jobs applied automatically. A user must complete and submit the
external application and then explicitly update its queue status.

## Job Providers

Search results include application URLs and provider attribution. They are
stored locally and deduplicated across providers. By default, results must be
remote and listings that explicitly require English are filtered. The role
match score is a local heuristic based on the title, tags, and description; job
listings are not sent to Groq for classification. Merely mentioning English
does not cause a listing to be filtered.

Each search result includes an application route and URL:

- `external_application_link`: the provider supplied a separate application
  link; open it and complete the application yourself.
- `job_listing_page`: only the listing page is known; review it for
  application instructions.
- `unavailable`: no usable application or listing link is available.

Search providers do not supply a verified recruiter email in a consistent
field, so do not infer one from a listing. Email applications require a
published contact address. Job feeds usually provide an application URL, not a
recruiter email address.

Remotive recommends no more than four requests per day, delays its feed by 24
hours, rejects more than two requests per minute, requires a link and credit,
and must not be republished on Google Jobs or LinkedIn Jobs. The six-hour
minimum cache respects that guidance. Keep provider attribution and source
links with listings, do not alter listing data, and do not sell access to
candidates or train models on provider data without permission:
[Remotive](https://remotive.com/api-documentation),
[Arbeitnow](https://www.arbeitnow.com/blog/job-board-api),
[Remote OK](https://remoteok.com/api),
[Himalayas](https://himalayas.app/jobs/api),
[Jobicy](https://jobicy.com/jobs-rss-feed),
[Get on Board](https://getonbrd.com/jobs/feed.xml), and
[Adzuna search documentation](https://developer.adzuna.com/docs/search).

Jobicy returns remote listings from the last seven days and requires credit
with a link to the source listing. Get on Board provides Latam and remote
listings through its XML feed, requires attribution and the unmodified
`public_url`, refreshes at least every 24 hours, and prohibits charging
candidates, reselling listings, or training models. Remote OK requires a
follow-back link, and Arbeitnow requests attribution with a link back.

Saved searches have a 2-8 hour interval and run while the embedded scheduler
is active. Provider data is cached for at least six hours and at most 24 hours
so Get on Board listings refresh at least daily and Remotive's request limits
are respected. The scheduler and provider workflows never send applications or
email; email delivery still requires explicit manual confirmation.

## Policies

All job data is stored locally on the device. The full policies are also
available in the Android app under **Settings > Policies**:

- [Privacy Policy](PRIVACY.md)
- [Terms of Use](TERMS.md)

## Contributing and Security

- [Contributing Guide](CONTRIBUTING.md)
- [Code of Conduct](CODE_OF_CONDUCT.md)
- [Security Policy](SECURITY.md)
- [Changelog](CHANGELOG.md)

Please report security vulnerabilities privately as described in
[SECURITY.md](SECURITY.md), not through public issues.

## Continuous Integration and Releases

GitHub Actions workflows live in `.github/workflows/` and use actions pinned
to commit SHAs. Dependabot keeps Gradle and GitHub Actions dependencies up to
date:

- `android-apk.yml` runs Android unit tests and lint, builds the app, and
  uploads debug APKs for each supported ABI on branches and pull requests.
- `codeql.yml` runs CodeQL static analysis for the Kotlin and Java Android
  sources.
- `release-please.yml` uses
  [Release Please](https://github.com/googleapis/release-please-action) with
  Conventional Commits to maintain a release PR and update `CHANGELOG.md` and
  `version.txt`, then creates the tag and GitHub Release when the release PR
  is merged. The same workflow builds signed release APKs for each supported
  ABI and attaches them to that GitHub Release.

### Release flow

1. Merge changes using Conventional Commit messages (`feat:`, `fix:`,
   `chore:`, etc.).
2. Release Please opens or updates a release PR with the next version and
   changelog entries.
3. Merge the release PR to create the `chesjob-vX.Y.Z` tag and GitHub Release.
4. The workflow builds, signs, verifies, and uploads one release APK per
   supported ABI to the GitHub Release.

Users can manually check for updates from **Settings > App updates**. ChesJob
checks GitHub Releases in the background about once a day by default when a
network is available. You can turn automatic checks off in **Settings > App
updates**. Android may defer background work; if notifications are enabled, a
notification appears when a newer release is found. The user must open
**Settings > App updates** to download the APK for the device architecture and
launch Android's package installer. Android may require allowing ChesJob to
install unknown apps, and the user must confirm each installation. Updates
are never installed silently.

Release signing uses the `ANDROID_KEYSTORE_BASE64`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`
repository secrets. Optionally configure a `RELEASE_PLEASE_TOKEN` repository
secret (a fine-grained PAT with repository contents and pull request
permissions) so CI checks run on release PRs and created tags. Without it,
Release Please uses the built-in `GITHUB_TOKEN`, and the release workflow still
builds the APK in the same run. Enable **Settings > Actions > General > Allow
GitHub Actions to create and approve pull requests** so Release Please can open
release PRs.

## Tests and Verification

Run Android verification from `android/`:

```powershell
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:compileDebugAndroidTestKotlin --console=plain
.\gradlew.bat :app:assembleDebug --console=plain
.\gradlew.bat :app:lintDebug --console=plain
```

Fix all reported lint errors, warnings, and hints before submitting changes.
The lint reports are written under `android/app/build/reports/`.

## License

The source code of this project is licensed under the Apache License, Version
2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for the full license and
attribution information.
