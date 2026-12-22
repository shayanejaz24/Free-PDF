# Cross-Platform Automation & Porting Roadmap

FreePDF started as a 100% native Android app (`app/`, Kotlin + Jetpack Compose). To avoid breaking the existing Android build while immediately automating all four target platforms (**Android**, **Windows**, **macOS**, and **iOS**), this repository uses a clean multi-target CI/CD layout:

## What Is Automated Right Now

Workflow: [`.github/workflows/multiplatform-release.yml`](.github/workflows/multiplatform-release.yml)

| Platform | Runner | Source | Output Artifact |
| --- | --- | --- | --- |
| **Android** | `ubuntu-latest` | `app/` (existing Phase 1–5 app) | `freepdf-android-apk` (debug APK) + unit tests; optional signed `.aab` |
| **Windows** | `windows-latest` | `platforms/desktop/` (Compose Desktop + Apache PDFBox) | `freepdf-windows-msi` (`.msi` installer) |
| **macOS** | `macos-latest` | `platforms/desktop/` (Compose Desktop + Apache PDFBox) | `freepdf-macos-dmg` (`.dmg` installer) |
| **iOS (Apple)** | `macos-latest` | `platforms/ios/` (SwiftUI + `PDFKit` via XcodeGen) | `freepdf-ios-simulator` (unsigned Simulator `.app` archive) |

Pushing a version tag (for example `git tag v1.0.0 && git push origin v1.0.0`) automatically publishes all built artifacts to a **GitHub Release**.

## Optional Repository Secrets for Signed Store Releases

- **Android (Google Play `.aab`)**: `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`
- **Windows / macOS / iOS Code Signing**: Authenticode `.pfx` (Windows), Apple Developer ID & notarization (macOS), Apple Team ID + `.p12` + provisioning profile (iOS `.ipa`)

## Porting Remaining Phase 1–5 Android Features

The existing Android models (`app/src/main/java/com/example/freepdf/model/*.kt`) are pure Kotlin and ready to share. Android-specific libraries map as follows:

| Feature | Android (`app/`) | Windows & macOS (`platforms/desktop/`) | iOS (`platforms/ios/`) |
| --- | --- | --- | --- |
| PDF Rendering & Editing | `pdfbox-android` + `PdfRenderer` | Apache `pdfbox` 3.x | Apple `PDFKit` |
| OCR | Google ML Kit | Tesseract / ONNX | Apple `Vision` framework |
| Document Scan | CameraX | File / Scanner import | `VNDocumentCameraViewController` |
| Secure Cert Vault | Android Keystore | Windows DPAPI / macOS Keychain | iOS Keychain |
