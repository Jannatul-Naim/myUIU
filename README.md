# myUIU

An unofficial app for United International University (UIU) students, for **Android** and
**Windows**. It puts UCAM, UCAM Cloud and ELMS in one place, signs you in automatically,
keeps your course files organised, and includes study tools.

> Not affiliated with UIU. Always confirm official results on UCAM.

## Download

Get the latest version from [Releases](https://github.com/Jannatul-Naim/myUIU/releases):

| Platform | File | Requires |
|---|---|---|
| Android | `myUIU-<version>.apk` | Android 8.0 or newer |
| Windows | `myUIU-<version>.exe` (installer) or `.msi` | Windows 10 or 11, 64-bit |

**Android:** open the APK. If asked, allow your browser or file manager to *Install unknown apps*.
Updates install over the old version and keep your saved logins.

**Windows:** run the installer. It installs for your user only (no administrator needed).
The first time you open a portal, myUIU downloads its built-in browser once (about 100 MB).

## Features

### Portals with automatic sign-in
- **UCAM**, **UCAM Cloud** and **ELMS** open inside the app.
- With a saved login, tapping a portal shows a *Signing in…* screen while the app fills in
  and submits your login, then lands you on the portal's home page.
- If the saved password is wrong, the login page is shown with a message. The app never
  retries in a loop.
- **Section Selection** opens UCAM Cloud's section selection page directly, signing in first if needed.
  UCAM Cloud uses your UCAM login, so you only save it once.
- Links to other sites open in your normal browser. Files you download from a portal are saved to
  `Downloads/myUIU`.

### ELMS files
- Press **Scan** to read your current trimester's courses through ELMS's official mobile web
  service (the same one the Moodle app uses). The app never scans on its own.
- It lists every file, folder, Google Drive link, Google Doc, Slides and Sheet. Sources include course
  topics, pages, announcements and assignments.
- Anything added since your last scan is marked **NEW**. Files changed by a teacher are marked
  **UPDATED**.
- Tap to download. Files are saved as `Downloads/myUIU/<Course>/<folder>/<file>`.
  **Download all** saves a whole course.
- Optional: **auto-download new files** after each scan (Android can limit this to Wi-Fi).
- **Public Google Drive** files are downloaded. Google Docs, Slides and Sheets are saved as PDF or
  Excel files. Public Drive folders are opened, so new files inside them are found too.
  **Private** Drive items are opened in your browser.

### Tools
- **CGPA Calculator**: your trimester GPA and new CGPA. Retakes replace the old grade without
  counting the credits twice.
- **Target CGPA**: the GPA you need this trimester to reach a goal.
- **Marks to Grade**: the UIU grading scale and a marks-to-grade converter.

### For testers
- **Save page for debugging** (portal menu) saves the current page to `Downloads/myUIU/debug`.
  This helps support pages the app doesn't understand yet. Typed values are removed, and so are
  passwords, tokens and cookies in the saved network log. Check the file before sharing it.

## Privacy and security

- Logins are stored **only on your device**, encrypted:
  - **Android:** AES-256-GCM with a key in the Android Keystore. Logins are excluded from backups.
  - **Windows:** Windows Data Protection (DPAPI). The key is tied to your Windows account.
- A login is only ever filled in on **its own portal's HTTPS pages**. Only those pages' main frame
  can send data back to the app. Other sites and embedded frames can't reach it.
- The app talks only to UIU's servers, Google Drive (for files your teachers linked) and, on
  Windows, JetBrains (to download the built-in browser once). There is no myUIU server, no
  analytics and no tracking.
- **Settings → Sign out of all portals** clears the portals' cookies and site data.

## UIU grading scale used

| Grade | Marks | Point |
|---|---|---|
| A | 90–100 | 4.00 |
| A- | 86–89 | 3.67 |
| B+ | 82–85 | 3.33 |
| B | 78–81 | 3.00 |
| B- | 74–77 | 2.67 |
| C+ | 70–73 | 2.33 |
| C | 66–69 | 2.00 |
| C- | 62–65 | 1.67 |
| D+ | 58–61 | 1.33 |
| D | 55–57 | 1.00 |
| F | < 55 | 0.00 |

The scale lives in `shared/src/commonMain/kotlin/com/myuiu/domain/grades/GradeScale.kt`.

## Building from source

You need JDK 17 or newer. For Android you also need the Android SDK (platform 35).
Android Studio sets both up for you.

```bash
./gradlew :shared:desktopTest
```

```bash
./gradlew :androidApp:assembleRelease
```

```bash
./gradlew :desktopApp:run
```

```bash
./gradlew :desktopApp:packageExe
```

The Windows installer can only be built on Windows. GitHub Actions builds it for every release.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the code is organised,
[docs/RELEASING.md](docs/RELEASING.md) for how to publish a release, and
[CHANGELOG.md](CHANGELOG.md) for what changed in each version.

## Roadmap

1. ~~Android + Windows, automatic sign-in, ELMS files~~ (1.1)
2. Section planner: pre-advised courses and open sections from UCAM Cloud during section selection
3. Faculty reviews by UIU students (sign in with a UIU email)
4. AI study help
5. iOS, macOS and Linux
