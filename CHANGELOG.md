# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Automatic employment-form detection with a long-press form-fill action on
  the floating accessibility control, a preview before filling, CV-based
  answers with Groq, step-by-step progression, natural delays, cancellation with
  partial progress, a daily limit of 15 forms, and an encrypted local fill log.
- Automatic CV language detection during PDF import without a manual language
  selector, keeping one Spanish and one English CV.

### Changed

- Groq AI is always used when an API key is configured; the Settings toggle was
  removed.

## [1.0.0] - 2026-12-23

### Added

- Android app (Kotlin and Jetpack Compose) with an embedded Kotlin backend,
  encrypted SQLite storage, and a local UI cache for vacancies, application
  send history, search results, saved searches, and the review queue.
- CV library management, on-device OCR capture, saved searches, and review
  workflows.
- AES-256-GCM field encryption at rest, encryption-key rotation, and Android
  Keystore protection for stored credentials.
- Job search providers: Remotive, Arbeitnow, Remote OK, Himalayas, Jobicy,
  Get on Board, and optional Adzuna integration.
- Groq-powered vacancy extraction and draft generation without sending CV PDF
  contents to the model.
- Manual confirmation email delivery through Gmail SMTP with validated PDF
  attachments, duplicate-send protection, and rate limits.
- GitHub Actions workflows for Android tests and APK builds, including signed
  GitHub Releases for tags starting with `v`.
- Open source documentation: README, privacy policy, terms, contributing
  guide, security policy, code of conduct, and changelog.

### Security

- Android builds disallow cleartext HTTP traffic and store credentials and
  database encryption keys encrypted with Android Keystore.
- CV PDF validation rejects unsafe PDFs and attachments are never persisted by
  email delivery.
