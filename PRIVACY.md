# Privacy Policy

ChesJob is a Job Application Assistant: a local-first, open source Android
application licensed under the Apache License, Version 2.0. This policy
describes the data stored by the application and its embedded backend, where
that data is kept, and when information is transmitted to external services.
The same policy is included in the Android application under **Settings >
Policies**, in English and Spanish.

## Local storage only

All job data is stored on your device:

- The embedded Kotlin backend keeps encrypted SQLite databases in app-private
  storage for vacancies, custom roles, CV metadata, email drafts, send-attempt
  history, rate limits, discovered listings, provider cache, saved searches,
  and the application review queue.
- The Android application also keeps an encrypted local cache for these
  collections and pending local operations.
- Imported CV PDF files are stored in app-private storage, organized by role.
- Preferences for theme, language, capture settings, and automatic update
  checks are kept locally.
- An encrypted local form-fill log and a daily form counter are kept in
  app-private storage.
- Credentials and database encryption keys are stored encrypted with Android
  Keystore. Database text fields are encrypted at rest with AES-256-GCM.
- Android backup is disabled. There is no user account, no cloud database, no
  remote mirror, and no automatic synchronization to an external service.

CV PDF files are stored in app-private storage and never leave your device
except as a short first-page excerpt used to detect the CV language when Groq
is configured, as extracted saved CV text (up to 6,000 characters, never the
full PDF) used to generate form answers when Groq is configured, or as an
explicit, confirmed email attachment. The full PDF is never sent to Groq. Diagnostic logging does not include credentials, email
addresses, or CV contents.

## When data leaves the device

Data is transmitted to third parties only when required by an app feature. The
automatic GitHub release check is enabled by default and can be disabled in
**Settings > App updates**:

- **Groq** receives captured job-post text, vacancy fields, CV metadata (role,
  language, filename, tags, and summary), and a short excerpt from the first
  page of an imported CV to detect its language, extract vacancy data, select
  an applicable CV, and draft messages. When you use automatic form filling and
  a Groq API key is configured, Groq also receives the saved CV text, form
  questions, job title, and company to generate answers. Groq never receives
  the full CV PDF.
- **Public job providers** (Remotive, Arbeitnow, Remote OK, Himalayas, Jobicy,
  Get on Board, and Adzuna only when configured) receive search queries and
  return public listings. Provider attribution and application links are
  preserved.
- **SMTP/Gmail**: when you explicitly confirm an email, the app sends the
  email and the validated CV PDF through your configured SMTP server. The SMTP
  credentials remain encrypted on your device.
- **GitHub Releases**: the app requests public release information when you
  manually check or during an approximately daily background check while
  automatic checks are enabled. Android may defer background work, and
  notifications must be enabled to receive an update alert. If you choose to
  update, the app downloads the APK matching
  your device architecture. GitHub receives ordinary network metadata, such as
  your IP address. No CVs, credentials, or app data are sent to GitHub. Android
  displays its package installer and requires your confirmation; the app never
  installs updates silently.
- The app connects directly to these external providers over HTTPS. The
  embedded backend does not expose a network server or send your data to any
  other service.

## Cookies and tracking

- The application does not use cookies, advertising identifiers, analytics,
  tracking profiles, or tracking technologies.
- Websites opened in the in-app browser or Chrome Custom Tabs may set their own
  cookies under their own policies. You can remove that browsing data through
  Android browser settings or by clearing application data.

## Device permissions

- **Internet**: used to contact public job providers, Groq, and your SMTP server
  when you enable those features, and GitHub when you manually check for or
  download an app update or when the scheduled background update check runs.
- **Install unknown apps**: Android may ask you to allow ChesJob to install
  APKs when you choose to install a downloaded update. Android still requires
  you to confirm each installation.
- **Notifications**: used to show capture-service status, form-filling
  progress with a cancel action, and (when enabled) new update alerts. Android
  13 and later require notification permission.
- **Accessibility service (optional)**: displays a floating capture control
  and reads visible screen text for capture only after you tap that control.
  On Android 11 and later, tapping the control may take a single screenshot to
  run on-device OCR when a post is an image or has no visible email. On Android
  8.1 through 10, you grant a screen capture permission in the app, and the
  service uses a temporary foreground service to capture a single frame only
  on that tap. The screenshot is processed locally for text recognition and is
  not stored or uploaded. Window change events are inspected only to detect
  employment application forms and enable the form-fill action in the floating
  control's long-press menu. Form filling runs only after you confirm a
  preview, never presses the final submit button, never solves CAPTCHAs or
  automates login, can be cancelled at any time, and is limited to 15 forms
  per day. The service does not record screens, capture screenshots in the
  background, or monitor other applications.
- **Screen capture (Android 8.1 through 10, optional)**: requested only when
  capture is enabled and the accessibility service is active, so the floating
  capture button can recognize image posts. You can stop and revoke it by
  turning capture off in the app or clearing application data.
- **Files and images**: accessed only when you explicitly select them. Image
  text recognition runs on-device using ML Kit and OpenCV, and images are not
  uploaded. PDF validation occurs on the device.
- The application does not request camera, microphone, contacts, location, or
  phone-state permissions.

## Your control and retention

Data remains on your device until you delete it. You can:

- Review, edit, or delete captured vacancies, CV metadata, custom roles, saved
  searches, and queued items from the application.
- Clear the local cache while keeping local CVs and pending changes from
  Settings.
- Delete all local data from Settings, or clear Android application data or
  uninstall the application to remove all device data.

No application form is submitted automatically and no email is sent without
your explicit per-vacancy confirmation.

## Changes

This policy may be updated as the application evolves. The current version is
included in the application and in this repository.
