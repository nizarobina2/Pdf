# PDF Kit

A fast, private, offline-first PDF utility for Android 5.0+ (API 21). Pure Java/XML, no ads,
no tracking, no account. Everything runs on-device using the platform PDF stack (`PdfRenderer` /
`PdfDocument`) plus pdfbox for text extraction, so the app is small, quick and smooth.
The UI is fully custom (own dialog/sheet/toolbar kit, own palette); no Material widgets.

## Features

- **Library first** — the home screen is your documents: a full-height grid with
  thumbnails, search, multi-select (share, delete, batch merge) and compact tool chips
  (Open, Merge, Images, Text, Extract). All other tools live under the "+" button.
- **Viewer** — a real continuous reader: pages stack vertically at full screen width,
  sized by their true aspect ratio with a gap between them, built on `PdfRenderer` with
  an LRU cache + prefetching. Pinch/double-tap zoom per page, tap to hide the chrome,
  floating page counter (no slider), thumbnail rail, document outline, full-text search
  with page jumps, password-protected PDF support, night mode, print and share.
  Reopens at your last page.
- **Edit inside the viewer** — tap the pencil and an icon toolbar appears: freehand
  pen, highlighter, tap-to-place text notes, color picker, undo, and "save copy" which
  flattens the annotations into a new PDF. Page-level operations (reorder, rotate,
  delete) and Split / Compress / Watermark / Export / Extract are in the viewer menu.
- **Create** — images to PDF (reorderable, EXIF-aware, A4/Letter/fit-to-image, quality
  control), text to PDF (paginated, adjustable font size), blank PDF.
- **Edit** — merge (ordered, drag to rearrange), split (every page / custom ranges / fixed
  batches), visual page editor (drag to reorder, tap to remove/restore, rotate pages),
  compress (three levels), text watermark (opacity/size/angle/tiled with live preview),
  export pages as JPEG images, extract full document text to `.txt` (pdfbox-based).
- **Pro (mock)** — a non-aggressive, ad-free Pro tier mock that "charges" in crypto only
  (BTC/ETH/USDT address + transaction-hash verification stub, stored locally). Free tier
  is fully usable; Pro removes batch limits. This is intentionally a mock: wire it to a
  real payment watcher before shipping.
- **Settings** — light/dark/system theme, Pro status, about.

## Building

Requirements: Android Studio Hedgehog or newer (or Gradle 8.2 + AGP 8.2), JDK 17, Android SDK Platform 33. No SDK 34 needed.

```bash
./gradlew assembleDebug      # debug APK
./gradlew assembleRelease    # release APK, signed with the debug key for convenience
```

The release build is signed with the debug keystore so the produced APK installs out of
the box. For a store release, add your own signing config in `app/build.gradle`.

Output: `app/build/outputs/apk/debug/app-debug.apk` or
`app/build/outputs/apk/release/app-release.apk`.

## Notes

- Encrypted (password-protected) PDFs can be opened for reading: enter the password once
  and the viewer works with the decrypted copy for the session.
- All file writes go to `Download/PDF Kit` (PDFs and text) and `Pictures/PDF Kit` (images).
- Icons are inline Material-style vector drawables; no emoji, no gradients, no glow.
