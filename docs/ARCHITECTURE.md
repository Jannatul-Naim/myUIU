# Architecture

myUIU is one Kotlin codebase for Android and desktop, built with
[Compose Multiplatform](https://www.jetbrains.com/compose-multiplatform/). Almost
everything, including screens, sign-in logic, the ELMS scanner and the calculators, lives in
shared code. Each platform adds only what the operating system must provide.

```
shared/          Kotlin Multiplatform library used by both apps
  commonMain/    All UI, logic and data code
  commonTest/    Tests (run on the desktop JVM: ./gradlew :shared:desktopTest)
  androidMain/   Android implementations (WebView, Keystore, MediaStore)
  desktopMain/   Desktop implementations (Chromium via KCEF, DPAPI, Downloads folder)
androidApp/      Android entry point, manifest, icon, signing
desktopApp/      Desktop entry point, window, Windows installer settings
```

## Layers (commonMain)

| Package | What it holds | Depends on |
|---|---|---|
| `platform` | `Platform` interface: storage, files, HTTP, browser opening | nothing |
| `domain.grades` | Grade scale and CGPA math | nothing |
| `domain.portal` | Portals, the login script, the sign-in state machine (`SignInController`), `PortalSession` | `platform` interfaces only |
| `domain.elms` | ELMS library models (courses, items, NEW/downloaded state) | nothing |
| `data` | `CredentialStore`, `AppSettings` | `platform` |
| `data.elms` | `MoodleClient` (web service), `DriveClient`, `ElmsScanner`, `LibraryMerger`, `ElmsRepository` | `platform`, Ktor |
| `ui` | Compose screens, navigation, theme | everything above |
| `AppGraph` | Creates and wires the objects above, once per app | everything |

Rules:
- `domain` code has no I/O and no platform calls, so it is easy to test.
- Screens never talk to the OS directly. They go through `Platform` or `expect` functions in
  `ui/PlatformUi.kt` (`PortalBrowser`, `PlatformBackHandler`, `rememberBrowserEngineStatus`).
- State that the UI shows is Compose state, changed on the main thread (`AppGraph.scope`).

## Platform pieces

| Need | Android | Desktop (Windows) |
|---|---|---|
| Embedded browser | System WebView | Chromium (JetBrains JCEF via KCEF), downloaded once on first launch |
| Page → app messages | `WebViewCompat.addWebMessageListener`, limited to the portal's origin | `CefMessageRouter` (`myuiuQuery`), app checks main frame and portal host |
| Network log for debug captures | `addDocumentStartJavaScript` | injected at `onLoadStart` |
| Password encryption | AES-256-GCM, Android Keystore key | Windows DPAPI (per Windows user) |
| Course files | `Downloads/myUIU` via MediaStore (Android 10+) or app folder (8–9) | `Downloads\myUIU` (the real Downloads folder, even if moved) |
| App data | `filesDir`, SharedPreferences | `%APPDATA%\myUIU` |

### Why the desktop browser hides instead of being covered
Chromium on desktop is a native window, which always draws above Compose content. While the
*Signing in…* screen shows, `PortalBrowser` shrinks the browser to 1 px. It keeps loading,
and it is started with background throttling turned off.

### Pinned browser runtime
KCEF downloads a *JetBrains Runtime with JCEF* package. myUIU pins the exact build that the bundled
JCEF classes were made for (`BrowserEngine.JBR_VERSION`/`JBR_BUILD`) and downloads it directly
from JetBrains, so upstream releases can't break the app. KCEF has been archived upstream. If a
future Windows update breaks it, possible replacements are Compose's own WebView or WebView2
through JNA. Only `PlatformUi.desktop.kt` and `BrowserEngine.kt` would change.

## Automatic sign-in

1. `PortalScreen` creates a `PortalSession`. If auto sign-in is on and a login is saved,
   `SignInController` starts in `SigningIn` and the overlay is shown.
2. After each page load on the portal's **own HTTPS host**, the platform browser injects
   `LoginScript`. It finds a form with exactly one visible password field, fills it, and (once per
   visit) submits it.
3. The script reports back over the bridge (`state`, `autosubmit`, `stuck`, `login`).
   - A page without a login form → `Done`: the overlay hides and the page is visible.
   - The login form again after submitting, or a single-page app stuck on it → `Failed`: the
     login page is shown with a message. Nothing is submitted again.
   - The deep link (e.g. Section Selection) is reopened once if the portal landed on its home page.
   - A 25-second timeout always reveals the page.
4. When the user signs in by hand, the script sends the typed login so the app can offer
   *Save login?*

UCAM Cloud is a single-page app, so the script waits longer (8 checks) before deciding a page has
no login form. UCAM Cloud has bot detection, so the app never automates anything after sign-in.

## ELMS scanning

`ElmsScanner` uses Moodle's mobile web service (`/login/token.php`, `/webservice/rest/server.php`):

- `core_course_get_enrolled_courses_by_timeline_classification` (in progress) → current courses
- `core_course_get_contents` → topics, files, folders, URLs, descriptions
- `mod_page_get_pages_by_courses`, `mod_assign_get_assignments`, news-forum discussions → more links and attachments
- Google Drive links found in any of that text, plus the contents of public Drive folders
  (`embeddedfolderview`), up to 2 levels deep

`LibraryMerger` compares a scan with the saved library (`elms_library.json`). New keys are
marked NEW, except on the very first scan. A changed `timemodified` marks an item UPDATED.
Download state is kept across scans. Item keys are stable: course + file URL, Drive id or link.

The web service token is stored encrypted next to the logins and refreshed automatically
when it expires.

## Testing

```bash
./gradlew :shared:desktopTest
```

The tests cover the grade math, Drive link parsing, Drive folder parsing, library merging,
file names, and a full scan against a fake ELMS. They also cover the sign-in state machine, the
login script inputs (escaping, host checks), and the saved-login fallback for UCAM Cloud.

## Versioning

`gradle/libs.versions.toml` holds `appVersionName` and `appVersionCode`. Bump both for each
release; Android refuses to install a lower `versionCode` over a higher one.
