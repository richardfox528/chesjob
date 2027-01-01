# Security Policy

## Supported versions

Security fixes are applied to the latest code on the default branch and to the
latest published release when applicable.

## Reporting a vulnerability

Please report security vulnerabilities privately through GitHub's private
vulnerability reporting:

1. Open the repository on GitHub.
2. Go to **Security > Advisories > Report a vulnerability**.
3. Include affected versions or commits, reproduction steps, impact, and any
   suggested remediation.

Do not open a public issue for a suspected vulnerability. Do not include real
API keys, app passwords, encryption keys, CV contents, personal data, or
production database contents in reports or screenshots; use redacted examples
where possible.

This is a volunteer project, so response times are best effort. Please allow
time for investigation and a coordinated fix before public disclosure.

## Security model

- The app is local-first: its embedded Kotlin backend stores SQLite databases
  in app-private storage under the app's private files directory. There is no
  cloud database, remote mirror, or exposed network API.
- Sensitive SQLite text columns are encrypted at rest with AES-256-GCM. The
  field-encryption keyring is wrapped by Android Keystore and rotates
  automatically, re-encrypting local databases in place.
- Groq, Gmail SMTP, and optional Adzuna credentials are entered in the app and
  stored encrypted with Android Keystore. Never commit or share credentials.
- Android backup is disabled for app data. The app disallows cleartext HTTP
  traffic and communicates with external providers over HTTPS.
- Email delivery requires the exact per-vacancy `SEND <vacancy_id>`
  confirmation, a validated plain PDF attachment, and respects duplicate-send,
  per-day, and per-minute limits.
- Search results, review-queue drafts, and provider data remain local; the app
  never submits external application forms automatically. Automatic form
  filling only pre-fills fields after a confirmed preview, never presses the
  final submit button, and records its local log encrypted at rest.
- Release signing keystores and passwords must only be stored as GitHub Actions
  secrets or locally; never commit a keystore, `keystore.properties`, or signed
  APK.
