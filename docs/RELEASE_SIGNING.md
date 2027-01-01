# Signed Android Release

This guide explains how to configure the Android release keystore in GitHub
Actions and how the signed APKs are published for each supported ABI. The
release workflow is
[`release-please.yml`](../.github/workflows/release-please.yml).

## 1. Keep the release keystore safe

- Reuse the same keystore for every update of the app. Replacing it can prevent
  users with an installed copy from updating to a newly signed APK.
- Store the keystore outside the repository and keep a secure backup.
- Never commit the keystore, passwords, or a signed APK.
- If an alias already exists, do not generate it again or delete it. Inspect the
  existing keystore and use its alias and passwords.

If this is the first signing key and no keystore exists, create it outside the
repository. Do not run this command to replace an existing key:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$keystore = Join-Path $env:USERPROFILE 'Documents\chesjob-release.jks'

& $keytool -genkeypair -v `
  -keystore $keystore `
  -storetype JKS `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -alias chesjob-release
```

Keytool prompts for the keystore password, certificate details, and key
password. Save the passwords securely. If you press Enter when prompted for the
key password, keytool uses the keystore password for the key.

## 2. Verify the keystore and alias

Set `$keystore` to the actual path of the keystore, then inspect the alias:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$keystore = Join-Path $env:USERPROFILE 'Documents\chesjob-release.jks'

& $keytool -list -v -keystore $keystore -alias chesjob-release
```

Enter the keystore password when prompted. Confirm that the output says
`Entry type: PrivateKeyEntry`. Use the exact alias shown by keytool. Do not
share passwords or paste the keystore contents into chat or logs.

## 3. Add the four GitHub repository secrets

In the repository, open **Settings → Secrets and variables → Actions**. Add the
following under **Repository secrets** (not Actions variables):

| Secret name | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 encoding of the same `.jks` file |
| `ANDROID_KEYSTORE_PASSWORD` | Password for the keystore |
| `ANDROID_KEY_ALIAS` | Exact alias in the keystore, for example `chesjob-release` |
| `ANDROID_KEY_PASSWORD` | Password for that alias; it may match the keystore password |

### Set `ANDROID_KEYSTORE_BASE64` with GitHub CLI

Authenticate GitHub CLI first with `gh auth login`, then run this in PowerShell.
It sends the encoded file to GitHub without printing the encoded value:

```powershell
$keystore = Join-Path $env:USERPROFILE 'Documents\chesjob-release.jks'

[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) |
  gh secret set ANDROID_KEYSTORE_BASE64 --repo richardfox528/chesjob
if ($LASTEXITCODE -ne 0) {
    throw 'Failed to set ANDROID_KEYSTORE_BASE64'
}
```

Change the path if the keystore is stored elsewhere. Change the repository
argument if the GitHub repository is different.

### Set the remaining secrets

Add `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and
`ANDROID_KEY_PASSWORD` in the same **Repository secrets** screen. Use the
passwords for the existing keystore and key; GitHub does not reveal saved
secret values afterward.

Check that all four names exist without displaying their values:

```powershell
gh secret list --repo richardfox528/chesjob
```

`ANDROID_KEYSTORE_PATH` is not a GitHub secret. The workflow creates a
temporary keystore path on its runner. `VERSION_NAME` and `VERSION_CODE` are
also set by the workflow.

## 4. Allow Release Please to create a pull request

Open **Settings → Actions → General** and enable **Allow GitHub Actions to
create and approve pull requests**.

`RELEASE_PLEASE_TOKEN` is optional. Add it as a repository secret only if a
personal access token is needed for release pull-request checks or repository
rules. The workflow uses `GITHUB_TOKEN` when this secret is absent.

## 5. Create and verify a release

1. Push changes to `main` using Conventional Commit messages such as `feat:`
   or `fix:`.
2. Release Please opens or updates a release pull request.
3. Review and merge that release pull request.
4. In **Actions**, confirm the Release Please run completes the
   **Build and attach signed release APKs** job.
5. In **Releases**, confirm the versioned release has four ABI-specific APKs
   attached.

The workflow builds the release only when Release Please creates a release.
Manually running the workflow does not by itself create signed APKs. Each APK
contains native libraries for one ABI, and the workflow verifies every APK
signature with `apksigner` before attaching them. Download and install only the
APK matching the target device:

| ABI | Typical target |
| --- | --- |
| `arm64-v8a` | Most current Android phones and tablets |
| `armeabi-v7a` | 32-bit ARM devices |
| `x86_64` | 64-bit x86 emulators and devices |
| `x86` | 32-bit x86 emulators and devices |

Release assets are named `chesjob-<version>-<abi>.apk`. If a signing secret is
missing or incorrect, the job should fail rather than publish unsigned APKs.

## Troubleshooting

- **Alias already exists:** inspect the existing keystore with `keytool -list`;
  do not generate or delete the alias.
- **Wrong password:** distinguish the keystore password from the key password.
  They are equal only if the key was created using the keystore password.
- **Missing secret:** confirm all four exact secret names exist at repository
  scope.
- **Signature verification fails:** confirm the Base64 secret came from the
  same keystore whose password, alias, and key password are stored in GitHub.
