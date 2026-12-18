# Releasing

GitHub Actions (`.github/workflows/build.yml`) tests and builds every push to `main`.
When you **publish a GitHub release**, it also attaches the files to that release:

- `myUIU-<version>.apk` (Android, signed with the release key)
- `myUIU-<version>.exe` and `myUIU-<version>.msi` (Windows installers)

## One-time setup: the Android signing key

Android only installs an update if it is signed with the same key as the installed app.
Store the key in the repository's secrets once:

1. In the folder with `myuiu-release.jks`, encode it:
   - Windows (PowerShell): `[Convert]::ToBase64String([IO.File]::ReadAllBytes("myuiu-release.jks")) | Set-Clipboard`
   - macOS/Linux: `base64 -w0 myuiu-release.jks` (macOS: `base64 -i myuiu-release.jks`)
2. On GitHub: **Settings → Secrets and variables → Actions → New repository secret**, add:
   - `MYUIU_KEYSTORE_BASE64`: the text from step 1
   - `MYUIU_STORE_PASSWORD`: `storePassword` from `keystore.properties`
   - `MYUIU_KEY_PASSWORD`: `keyPassword` from `keystore.properties`

Without these secrets the workflow still builds, but signs with a throwaway key. That APK can't
update an installed myUIU, so it is named `myUIU-<version>-test-key.apk` and is never attached to
a release. Attach a release-signed APK yourself instead (see below).

Never commit `myuiu-release.jks` or `keystore.properties` (both are in `.gitignore`).
Keep a backup of both. If they're lost, users must uninstall and reinstall to update.

## Making a release

1. Bump `appVersionName` and `appVersionCode` in `gradle/libs.versions.toml`.
2. Add the version to the top of [CHANGELOG.md](../CHANGELOG.md), then push to `main`.
3. Wait for the **Build** workflow on `main` to pass.
4. On GitHub: **Releases → Draft a new release**. Create tag `v<version>` (e.g. `v1.1.0`) on `main`.
   Use the version's section of `CHANGELOG.md` as the notes, and **Publish**.
5. The workflow builds and attaches the EXE and MSI in about 15 minutes, and the APK too if the
   signing secrets are set.

### If the files didn't attach

Attach them to the existing release without making a new one:

1. On GitHub: **Actions → Build → Run workflow** (on `main`).
2. In **Attach the built files to this existing release**, type the tag, for example `v1.1.0`.
3. Click **Run workflow**. It builds the tag's code and attaches the files in about 15 minutes.

### If the signing secrets aren't set

Build the APK on a computer that has `myuiu-release.jks` and `keystore.properties` in the project
folder, then drag it into the release's files:

```bash
./gradlew :androidApp:assembleRelease
```

The APK is `androidApp/build/outputs/apk/release/androidApp-release.apk`. Rename it to
`myUIU-<version>.apk` before attaching it. The workflow won't replace it.

## Windows installer notes

- The installer is per-user: no administrator rights, and no Windows SmartScreen admin prompt.
  Windows may still show *Windows protected your PC* for an unsigned app. Choose
  *More info → Run anyway*. Signing the installer needs a paid code-signing certificate.
- `upgradeUuid` in `desktopApp/build.gradle.kts` must never change. It lets new versions
  replace the installed one.
- MSI versions must be `MAJOR.MINOR.PATCH` with MAJOR below 256.
