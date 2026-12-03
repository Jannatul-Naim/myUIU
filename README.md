# myUIU

An unofficial Android app for United International University (UIU) students.
It puts the university portals and study tools in one place.

> Not affiliated with UIU. Always confirm official results on UCAM.

## Features

**Portals (built-in browser)**
- **UCAM**: results, grades, registration, accounts (`ucam.uiu.ac.bd`)
- **UCAM Cloud**: section selection and student services (`ucamcloud.uiu.ac.bd`)
- **ELMS**: courses, lecture files, assignments (`elms.uiu.ac.bd`)
- **UIU website**: notices and the academic calendar
- Stays signed in between launches (cookies are kept)
- Downloads lecture slides and PDFs to your phone's Downloads folder
- Lets you upload files for ELMS assignment submissions
- Opens links to other sites in your normal browser

**Saved passwords**
- After you sign in, the app asks *"Save login for UCAM?"*. You can also add or edit logins in **Settings**.
- Saved logins are filled in for you the next time you open that portal. You can turn on **Sign in automatically** to also press the login button.
- Passwords are encrypted with AES-256-GCM using a key in the Android Keystore. They stay on the phone and are excluded from backups and device transfers.
- A login is only filled in on its own portal's site. The capture channel is limited to that portal's origin, using `WebViewCompat.addWebMessageListener`, so other sites and embedded frames can't read or send passwords.
- Forms with more than one password field, such as "change password", are ignored.

**Tools**
- **CGPA Calculator**: enter credits done and your current CGPA, then add this trimester's courses. It shows your trimester GPA and new CGPA. Retakes replace the old grade without counting the credits twice. Your inputs are saved between launches.
- **Target CGPA**: the GPA you need this trimester to reach a goal CGPA.
- **Marks to Grade**: the UIU grading scale, plus a converter from marks out of 100 to a letter grade.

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

To change the scale, edit `core/src/main/kotlin/com/myuiu/core/GradeScale.kt`.

## Project layout

```
core/   Plain Kotlin: grade scale and CGPA math, with unit tests
app/    Android app (Kotlin + Jetpack Compose + Material 3)
  data/          Portal list, encrypted CredentialStore, AppSettings
  ui/home/       Home screen
  ui/portal/     WebView portal screen + login fill/capture script
  ui/tools/      CGPA, Target CGPA, Marks to Grade
  ui/settings/   Saved logins, auto sign-in, sign out
```

## Install on your phone

1. Copy `myUIU-1.0.0.apk` (or `app/build/outputs/apk/release/app-release.apk`) to your phone.
2. Open it. If Android asks, allow your file manager or browser to **Install unknown apps**.
3. Tap **Install**. Requires Android 8.0 or newer.

The APK is signed with a development key. If a later build is signed with a different
key, uninstall the old app first; saved logins will need to be re-entered.

## Build

You need Android Studio (Ladybug or newer), or JDK 17+ with the Android SDK (platform 35).

1. Open the folder in Android Studio and let Gradle sync.
2. Run the `app` configuration on a phone or emulator (Android 8.0+).

From the command line:

```bash
./gradlew :core:test
```

```bash
./gradlew :app:assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

UI smoke tests (Robolectric) live in `app/src/test`:

```bash
./gradlew :app:testDebugUnitTest
```
