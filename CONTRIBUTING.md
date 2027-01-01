# Contributing to ChesJob

Thanks for your interest in improving ChesJob. Contributions of bug reports,
documentation fixes, tests, and focused code changes are welcome.

By participating in this project you agree to follow the
[Code of Conduct](CODE_OF_CONDUCT.md). For security issues, follow
[SECURITY.md](SECURITY.md) instead of opening a public issue.

## Development setup

ChesJob is an Android app with an embedded Kotlin backend. Open `android/` in
Android Studio, or use the Gradle wrapper from `android/`.

### Requirements

- JDK 17 or later.
- Android SDK 37.1 and build tools.
- A device or emulator running Android 10 (API 29) or later.

### Build and checks

From `android/` in PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:compileDebugAndroidTestKotlin --console=plain
.\gradlew.bat :app:assembleDebug --console=plain
.\gradlew.bat :app:lintDebug --console=plain
```

Fix all reported lint errors, warnings, and hints before submitting Android
changes. Do not commit `android/local.properties`, build outputs, keystores, or
signed APKs.

### Dependency management

Android dependency versions are declared in
`android/gradle/libs.versions.toml`. When updating a dependency, change the
version or library entry there and run the Android checks above. Keep the
Gradle wrapper files committed with any wrapper update.

## Project rules

- Keep the app aligned with the local-first security model: the embedded
  Kotlin backend stores data only on the device, there is no cloud database or
  remote mirror, and the app does not expose a network API.
- Preserve encrypted local storage: credentials and database encryption keys
  use Android Keystore, and sensitive SQLite fields are encrypted at rest.
- Never submit external application forms automatically. Form filling may only
  pre-fill fields after an explicit preview confirmation, must never press the
  final submit button, must never solve CAPTCHAs, and must never automate login
  or account creation.
- Never send email without the explicit per-vacancy confirmation.
- Preserve provider attribution, application URLs, request limits, and cache
  intervals. Do not scrape login-protected sites.
- Never send full CV PDF files to Groq. Only vacancy fields, CV metadata, the
  short first-page excerpt used for language detection, and saved CV text
  extracted for form answers may be sent for language detection, drafting, CV
  selection, and form answers.
- Treat job descriptions from external feeds as untrusted text.
- Do not commit secrets, keystores, `keystore.properties`, SQLite databases,
  logs, or generated APKs/AABs.
- Keep source files and UI components focused; prefer extracting cohesive
  helpers over growing a single file.
- Keep the legacy `chester` names in the Android package and in stored
  cryptographic identifiers (`chester-local-data-at-rest-v1`, `enc:v1:`);
  they are compatibility identifiers and changing them breaks existing device
  data.
- All new or changed text, identifiers, comments, documentation, and tests must
  be written in English.

## Pull requests

1. Create a focused branch from `main` or `master`.
2. Include tests for behavior changes and update documentation when needed.
3. Update [CHANGELOG.md](CHANGELOG.md) under `Unreleased` for user-visible
   changes.
4. Make sure Android checks pass locally or in GitHub Actions.
5. Describe the problem, the approach, and any security or privacy impact in
   the pull request description.

## Commit messages and releases

Use clear, concise Conventional Commit messages. Release Please reads them to
calculate the next semantic version and update `CHANGELOG.md`:

- `feat:` for new features (minor release)
- `fix:` for bug fixes (patch release)
- `perf:` for performance improvements
- `refactor:` for internal code changes without intended behavior changes
- `docs:` for documentation-only changes
- `test:` for test-only changes
- `style:` for formatting or style changes without behavior changes
- `build:` for build system or dependency changes
- `ci:` for continuous integration and workflow changes
- `chore:` for maintenance tasks
- `revert:` for reverting a previous commit
- Add `!` after the type or scope (for example, `feat!:` or `fix(api)!:`) for
  breaking changes. A `BREAKING CHANGE:` footer is also supported.

`feat:` creates a minor release, `fix:` creates a patch release, and breaking
changes create a major release. Maintenance types such as `docs:`, `test:`,
`chore:`, `build:`, and `ci:` do not normally trigger a release by themselves.
When commits are merged to `main`/`master`, Release Please opens or updates a
release PR. Merging that PR creates the `chesjob-vX.Y.Z` tag and GitHub
Release, then builds and attaches the signed Android APKs.

## License

By contributing, you agree that your contributions are licensed under the
Apache License, Version 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
