# TextSnap – Smart OCR Scanner & Notes

**TextSnap** is an offline-first, production-structured Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **CameraX**, **Tesseract4Android (Bangla + Mixed OCR)**, **Google ML Kit (English & Live Preview)**, **Room**, **DataStore**, **EncryptedSharedPreferences**, **WorkManager**, and **Hilt**.

## Architecture
- `com.textsnap.app.data.local`: Room entities (`NoteEntity`, `FolderEntity`), DAOs, `TextSnapDatabase`, and `UserPreferencesRepository` (DataStore).
- `com.textsnap.app.data.repository`: `NoteRepository` and `FolderRepository`.
- `com.textsnap.app.ocr`: `TextRecognitionEngine` (dual-engine orchestrator), `TesseractOcrEngine` (`ben`, `eng`, `ben+eng`), `TessDataManager`, `OcrModels`, `OcrTextAssembler`, `OcrPostProcessor`, `ImageUtils`, and `ImageProcessor`.
- `com.textsnap.app.pdf`: `PdfGenerator` (native `android.graphics.pdf.PdfDocument`).
- `com.textsnap.app.card`: `BusinessCardParser`.
- `com.textsnap.app.table`: `TableExtractor` & `TableExporter` (CSV, Markdown, XLSX).
- `com.textsnap.app.security`: `SecureStorageHelper` (Android Keystore `MasterKey` + `EncryptedSharedPreferences`).
- `com.textsnap.app.worker`: `TrashCleanupWorker` (WorkManager 30-day trash & orphan scan cleanup).
- `com.textsnap.app.ui`: Jetpack Compose Material 3 screens (`HomeScreen`, `NotesListScreen`, `ScannerScreen`, `ImageEditScreen`, `TextSelectionScreen`, `NoteEditorScreen`, `PdfScannerScreen`, `CardScannerScreen`, `TableScannerScreen`, `TrashScreen`, `SettingsScreen`) + `TextSnapNavGraph`.

## Privacy & Security
- **100% Offline-First**: No `INTERNET` permission is declared; no documents or notes are uploaded to external servers.
- **Auto-Delete Scan Images**: Disable **Store original scan images** in **Settings → Privacy & Storage** to automatically delete captured image files right after OCR extraction.
- **Runtime Permissions**: Camera permission is requested only when opening the scanner; Contacts export uses Android's native `ContactsContract.Intents.Insert.ACTION` confirmation screen.

## Bengali OCR Setup (`ben.traineddata`)
1. Download `ben.traineddata` (and optionally `eng.traineddata`) from [tesseract-ocr/tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast).
2. Place them in `app/src/main/assets/tessdata/` before building, **or** import them directly in-app via **Settings → OCR & Language Models → Import**.

## Build & Run
1. Open `TextSnap/` in **Android Studio Ladybug (2024.2.1)+** with **JDK 17** and **Android SDK 35**.
2. Let Gradle sync `gradle/libs.versions.toml` dependencies.
3. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```
4. Deploy to an Android device (API 26+).

## Generating a Signed Release APK
1. Create a release keystore (once):
   ```bash
   keytool -genkey -v -keystore textsnap-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias textsnap
   ```
2. In Android Studio, choose **Build → Generate Signed App Bundle / APK → APK**, select `textsnap-release.jks`, enter your keystore/key passwords, choose the `release` build variant, and click **Create**.
3. Alternatively, add a `signingConfigs { create("release") { ... } }` block in `app/build.gradle.kts` and run:
   ```bash
   ./gradlew assembleRelease
   ```
   The signed APK will be output to `app/build/outputs/apk/release/app-release.apk`.
