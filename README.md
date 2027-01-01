# AI Document Scanner (Android)

Kotlin + Jetpack Compose app that follows the 6-stage workflow:

| Stage | What happens | Where in code |
|---|---|---|
| 1. Start | Splash screen, 3-slide onboarding, home with recent scans, folders, search, **+ Scan** | `MainActivity`, `OnboardingScreen`, `HomeScreen` |
| 2. Capture | Camera (ML Kit Document Scanner: AI edge detection, auto-capture, multi-page), import photos, import PDF | `Scanner.kt`, `HomeScreen` |
| 3. AI enhance | Auto crop, perspective fix, shadow removal and filters in the scanner; extra Auto / Gray / B&W enhance in Review | ML Kit + `DocumentRepository.enhance` |
| 4. AI understand | On-device OCR (ML Kit), smart classify (receipt, invoice, ID...), auto title, tags, summary | `OcrEngine`, `SmartClassifier`, `DocAssistant` |
| 5. Review & edit | Reorder, rotate, delete, sign, enhance, edit text → **Looks good?** No = rescan (add pages / retake all), Yes = save | `ReviewScreen` |
| 6. Save & share | Folder, tags, title; save copy to phone as PDF/JPG/TXT/DOCX; share; search; Ask AI; lock with PIN; Google auto-backup | `SaveScreen`, `DocumentScreen`, `SettingsScreen` |

## Build the APK

1. Unzip, then in Android Studio choose **File → Open** and select the `AIDocScanner` folder.
2. Let Gradle sync (first sync downloads dependencies; needs internet).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
   The APK appears at `app/build/outputs/apk/debug/app-debug.apk`; copy it to your phone and install.
   Or plug in a phone with USB debugging on and press **Run**.

Requirements: Android Studio Ladybug (2024.2) or newer, JDK 17 (bundled with Studio), phone on Android 8.0+ with Google Play services.

## AI modes

* **Offline (default)** – ML Kit OCR on the device plus rule-based classification and Q&A. Nothing leaves the phone.
* **Gemini (optional)** – Settings → paste a free key from https://aistudio.google.com. Titles, summaries and Ask-AI answers then come from Gemini. Only extracted text is sent.

## Notes

* No camera permission is needed: the ML Kit scanner runs inside Google Play services.
* The first scan may take a few seconds while Play services downloads the scanner module.
* Package name: `com.ammar.aiscanner` (change `applicationId` in `app/build.gradle.kts` if you like).
* The app is free with ads (AdMob). Copy `admob.properties.example` to `admob.properties` for real ad ids; debug and QA builds always use test ads.
* Release builds are signed using `keystore.properties`, which is not in this repository.
* Google Play graphics, listing and privacy policy are in `store/`. Rebuild the graphics with `python tools/store_art.py`.
* DOCX export contains the title, AI summary and extracted text (no images). Use PDF or JPG for page images.
