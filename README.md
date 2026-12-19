# FreePDF (Android · Phases 1–5 Complete)

FreePDF is a free, open-source, privacy-first PDF viewer and editor built with **Kotlin** and **Jetpack Compose**. Every core PDF operation—rendering, search, annotations, local e-signatures, AcroForm editing, content editing, page organization, format conversions, camera scanning, AES-256 encryption, permanent redaction, metadata sanitization, on-device OCR, PDF comparison, and cryptographic PKCS#12 digital signing—runs 100% locally on-device with no sign-up, no watermarks, and no usage limits.

## Implemented Features

### Phase 1 — Viewer & Core
- **Open & Multi-Tab Workspace**: Open one or more PDFs via Android's Storage Access Framework (`OpenMultipleDocuments`), `ACTION_VIEW` intents, or Drag-and-Drop; includes a built-in sample PDF guide and automatic prompt for password-protected PDFs.
- **Virtualized Lazy Rendering**: Hardware-accelerated `android.graphics.pdf.PdfRenderer` with a memory-bounded `LruCache` so 500+ page documents scroll smoothly.
- **Zoom, Fit & Scroll Modes**: Pinch-to-zoom, zoom in/out controls, Fit Width / Fit Page, Continuous vertical scroll, and Single-page horizontal pager.
- **Navigation Sidebars**: Lazy-loaded Thumbnails sidebar and hierarchical PDF Outline / Bookmarks sidebar with user-bookmark creation and removal.
- **Full-Text Search & Highlights**: Background search across all pages via Apache PDFBox-Android with bounding-box highlight overlays and previous/next match navigation.
- **Text Selection & Copy**: Long-press or toggle Select Text mode to tap-select words with draggable tear-drop selection handles (or select an entire page) and copy to the clipboard.
- **Dark Mode & Night-Ink Reading**: System/Light/Dark studio theme plus optional color-inverted PDF page rendering.
- **Keyboard Shortcuts & Adaptive Layout**: Responsive three-pane layout for tablets/foldables, bottom sheets/drawers for phones, and hardware keyboard shortcuts (`Ctrl+O`, `Ctrl+S`, `Ctrl+F`, `Ctrl+Z`, `Ctrl+Y`, `Ctrl++/-`, `Ctrl+0`, arrows).
- **One-Tap Save, Quick Downloads & Share Sheet**: Save directly back to the original SAF document (when write permission is granted), one-tap **Save to Downloads**, **Share PDF** via Android's share sheet (`FileProvider`), or **Export As…**.

### Phase 2 — Annotate, Sign & Forms
- **Text Markups**: Highlight, underline, and strikethrough (snaps to embedded PDF words when present, or draws over scanned regions).
- **Drawing & Shapes (Stylus + Palm Rejection)**: Freehand ink, rectangle, ellipse, line, and arrow tools with color swatches, stroke-width selector, `PointerType.Stylus` pressure-sensitive variable-width ink strokes, and touch palm rejection when a stylus is active.
- **Tactile Touch Handles**: Selected text boxes, stamps, shapes, images, text edits, and redaction boxes render `48.dp` corner/endpoint resize and drag handles directly on the PDF canvas.
- **Notes, Text Boxes & Stamps**: Pinned sticky-note comments, editable multi-line text boxes, and preset or custom stamps (`APPROVED`, `CONFIDENTIAL`, `DRAFT`, `REVIEWED`, `URGENT`, `FINAL`).
- **Images (Gallery or Camera) & Local E-Signatures**: Prominent **Add Image** action in both Annotate and Edit toolbars letting you pick from Gallery (`PickVisualMedia`) or snap a new photo with the Camera (`TakePicture`) and place/drag/resize on any page; draw (with stylus pressure), type, or upload e-signatures stored locally in `filesDir/signatures/`.
- **Interactive PDF Forms**: Fill existing AcroForm fields (text, checkbox, radio, dropdown), place new custom form fields onto any page, and optionally flatten forms on export.
- **Undo/Redo & Local Session Persistence**: Full undo/redo and DataStore session auto-save across all edits.

### Phase 3 — Edit Content
- **Unicode & CJK Bundled Font Engine**: Bundles subsetted `Noto Sans` TrueType fonts (`Latin/Cyrillic/Greek`, `Devanagari`, `Japanese`, `Korean`, `Simplified Chinese`) via `PDType0Font` so non-ASCII and CJK edits never drop characters.
- **Edit Existing Text & Add Styled Text**: Tap any line of PDF text to change its wording, font (`Helvetica`, `Times Serif`, `Courier Mono` with automatic Unicode/CJK fallback), size, and color, or place new styled text blocks anywhere on a page.
- **Add, Move, Resize & Delete Images**: Prominent **Add Image** option (Gallery or Camera) plus tap-to-move, drag-corner resize, and delete controls for both embedded PDF images and inserted photos.
- **Add, Remove, Replace & Crop Pages**: Insert blank pages, delete pages, replace the current page from another PDF, or crop page margins (current page or all pages) with snapshot-backed undo/redo.
- **Headers, Footers, Page Numbers & Bates Numbering**: Configure top/bottom left-center-right slots, automatic `Page X of Y` numbering, and sequential Bates stamps (`Prefix + zero-padded number`).
- **Watermarks & Page Backgrounds**: Apply angled translucent text watermarks and soft paper background tints across the document.
- **URL & Internal Page Links**: Tap existing links to navigate pages or open URLs, or drag/tap to add, edit, and delete external URL and internal page links.

### Phase 4 — Organize & Convert
- **Visual Page Manager**: Drag-to-reorder (plus accessible arrow buttons), rotate pages, duplicate, delete, or extract selected pages into a new tab with snapshot Undo/Redo.
- **Merge & Split PDFs**: Merge any mix of open workspace tabs and device PDFs in chosen order; split by page ranges (`1-3, 4-6`), every N pages, max file size (KB), or document bookmarks (open as tabs or export `.zip`).
- **Compress with Quality Presets**: Low / Medium / High presets downsample embedded raster images and strip redundant metadata/thumbnails while reporting before/after file sizes.
- **Format Conversions (100% On-Device)**:
  - **PDF → Images (PNG/JPG)**: Export rendered pages into a local `.zip` archive.
  - **Images → PDF**: Multi-select images via the zero-permission Android Photo Picker into a multi-page PDF.
  - **PDF → Text / Word / Excel / PowerPoint**: Extract plain text (`.txt`), layout-aware OOXML bordered `<w:tbl>` tables & paragraphs (`.docx`), X-column-anchor aligned spreadsheets (`.xlsx`), and per-page slides (`.pptx`).
  - **HTML / TXT / CSV / DOCX / XLSX → PDF**: Convert local documents into clean paginated PDFs with Unicode/CJK font support.
- **CameraX Scan to PDF with Perspective Crop**: Multi-page camera capture with runtime permission handling, automatic quad corner detection & interactive 4-corner perspective flatten/warp, document enhancement filters (`Color`, `Enhanced`, `B&W Doc`), and direct PDF creation.

### Phase 5 — Security & Advanced
- **Password Protect & Unlock (AES-256 / AES-128)**: Protect exported PDFs with separate User and Owner passwords, selectable encryption strength (`AES-256` or `AES-128`), and granular permissions (Print, Copy, Modify, Annotate, Fill Forms, Assemble, Accessibility). Locked PDFs automatically prompt for a password when opened, and encryption can be stripped from unlocked tabs.
- **True Permanent Redaction**: Draw and resize redaction boxes over sensitive text, raster images, or annotations, then click **Apply Redact** to permanently remove intersecting glyphs from the PDF content stream, black out intersecting embedded image pixels, strip overlapping links/annotations, and burn opaque black boxes.
- **Remove Metadata & Sanitize Document**: Inspect document properties (`Info` keys, XMP stream, JavaScript/actions, embedded attachments, annotations, bookmarks) and selectively strip hidden data on-device.
- **Multi-Language On-Device OCR**: Uses bundled Google ML Kit Text Recognition (`Latin`, `Chinese`, `Devanagari`, `Japanese`, `Korean`) paired with bundled `Noto Sans` subsetted `PDType0Font`s to embed an invisible searchable text layer (`RenderingMode.NEITHER`) across all pages or the current page.
- **Compare Two PDFs (Text + Visual Pixel-Diff)**: Side-by-side comparison against another open tab or external PDF with visual page thumbnails, color-coded `+`/`-` LCS line diffs, and **Visual Pixel-Diff** bitmap overlays highlighting pixel additions, removals, and modifications with `% changed` telemetry.
- **Cryptographic Digital Signatures, Keystore Vault & Trust Verification**:
  - Import `.p12`/`.pfx` PKCS#12 certificates or generate an on-device RSA-2048 `.p12` certificate via BouncyCastle.
  - Save certificates in the **Android Keystore (`AES/GCM/NoPadding`) Encrypted Vault** for one-tap reuse without re-typing passwords.
  - Sign PDFs using `PDSignature` (`adbe.pkcs7.detached`) + `saveIncremental`, with optional HTTPS **RFC 3161 TSA** cryptographic timestamping.
  - Automatically verify CMS payloads, detect post-sign byte tampering (`INVALID_TAMPERED`), and validate signer chains against Android's system Root CA trust store (`TRUSTED_CA` / `VALID_SELF_SIGNED`).
- **Optional AI Assistant Sidebar**: Opt-in sidebar powered by Firebase AI Logic + App Check (`Summarize PDF`, `Explain Page`, `Action Items`, and Q&A). Document text excerpts never leave the device unless you explicitly open the AI sidebar and trigger a request.

## Setup, Build & Deploy Instructions
1. **Prerequisites**: Android Studio Ladybug+ (or JDK 17+) and Android SDK 36 (`minSdk 24`).
2. **Firebase AI Logic (Optional AI Sidebar)**:
   - `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` configure Firebase AI Logic and App Check (`Play`/`reCAPTCHA` for release, `DebugAppCheckProviderFactory` for debug builds).
3. **Build Debug APK**:
   ```bash
   ./gradlew :app:assembleDebug
   ```
4. **Run Unit & Robolectric Tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
5. **Release Build (APK / AAB)**:
   Configure release signing keys via environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run:
   ```bash
   ./gradlew :app:bundleRelease
   ```

## Known Limitations
- **PDF ↔ Word / Excel / PowerPoint Fidelity**: On-device OOXML conversion uses spatial X-column anchor clustering to infer `.docx` bordered `<w:tbl>` tables and `.xlsx` cells. Complex nested multi-column magazine layouts, embedded vector charts, or VBA macros are simplified.
- **Font Matching for In-Place Text Edits**: Newly added/edited text uses bundled subsetted `Noto Sans` TrueType fonts (`PDType0Font`) whenever Unicode or CJK scripts appear, rather than extracting proprietary embedded subsets from third-party PDFs.
- **Raster Compression**: Compression re-encodes embedded bitmap images and strips redundant metadata; pure-vector text PDFs show modest size changes.
- **Root CA Trust & Offline Timestamping**: Signature trust inspection verifies CMS cryptographic digests locally and validates certificate chains against Android's system `TrustManagerFactory` roots rather than Adobe's proprietary AATL list; attaching an RFC 3161 timestamp requires an optional HTTPS TSA endpoint and active internet connectivity.
- **Optional AI Context Window**: The opt-in AI Assistant extracts up to ~42,000 characters of text prioritized around the active page; scanned PDFs should run On-Device OCR first so text is available.

## License
Released under the [MIT License](LICENSE).
