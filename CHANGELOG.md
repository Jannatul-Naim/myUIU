# Changelog

What changed in each version of myUIU. Versions follow `MAJOR.MINOR.PATCH`.

## 1.1.0 (2026-12-17)

### New
- **Windows app.** myUIU now runs on Windows 10 and 11 (64-bit), with the same portals, ELMS files
  and tools as on Android. The first time you open a portal, it downloads its built-in browser
  once (about 100 MB).
- **ELMS files.** Press **Scan** to list your current trimester's files: slides, documents, folders
  and Google Drive links from course topics, pages, announcements and assignments.
  - Files added since your last scan are marked **NEW**, and files a teacher changed are marked
    **UPDATED**.
  - Download one file, or a whole course at once, to `Downloads/myUIU/<Course>`.
  - **Download new files automatically** after each scan, in Settings. On Android this can be
    limited to Wi-Fi.
  - Public Google Drive files are downloaded. Google Docs, Slides and Sheets are saved as PDF or
    Excel. Private Drive items open in your browser.
- **Section Selection** on the home screen opens UCAM Cloud's section selection page, signing you
  in first if needed.
- **Save page for debugging** in the portal menu, for reporting pages the app doesn't handle yet.
  Passwords, tokens and cookies are removed from the saved file.

### Changed
- **Sign in automatically** now shows a *Signing in…* screen and takes you to the portal's home
  page.
- If a saved password doesn't work, you see the login page with a message. The app never retries
  in a loop. If a portal's own check (such as UCAM Cloud's *Verifying you're human*) doesn't
  finish, the app says so and lets you sign in yourself.
- In the login editor, the keyboard's **Next** key moves to the password and **Done** saves.

### Upgrading
- Android: installs over 1.0.0 and keeps your saved logins.
- Windows: logins are encrypted with Windows Data Protection (DPAPI) and stay on your PC.

## 1.0.0 (2026-12-03)

First release, for Android.

- **Portals in one app:** UCAM, UCAM Cloud, ELMS and the UIU website, with sign-in kept between
  launches, file downloads and assignment uploads.
- **Saved logins:** optionally save your UCAM, UCAM Cloud and ELMS passwords. They are encrypted
  on your phone, filled in only on their own portal, and never uploaded or backed up.
- **CGPA Calculator:** trimester GPA and new CGPA, with retake support.
- **Target CGPA:** the GPA you need this trimester to reach your goal.
- **Marks to Grade:** the UIU grading scale and a marks-to-grade converter.
