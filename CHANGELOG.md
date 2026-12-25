# Changelog

Based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [0.8.3] - 2026-12-25

### Changed
- First version published in the public repository. The APK installs over the previous one and keeps your data.
- Documentation in American English.

## [0.8.2] - 2026-12-25

### Changed
- The app name no longer includes "teste" (test).

## [0.8.1] - 2026-12-24

### Changed
- Suggested name for the data repository: `skan-data`.

## [0.8.0] - 2026-12-24

### Added
- **GitHub backup**, off by default: documents go as PDF or JPG to your own private repository.

## [0.7.2] - 2026-12-24

### Changed
- New widget symbol: `scan-line`.

## [0.7.1] - 2026-12-24

### Fixed
- **Multiple items:** photos and sheets that are close together or touching are now separated, even when there are many. Previously, they became a single block or were left out.

## [0.7.0] - 2026-12-24

### Added
- **Send to:** sharing shows the installed family apps first. Recognized text goes to those that open neither PDF nor images.
- Images sent by another app become a document.

## [0.6.0] - 2026-12-24

### Added
- **Document text:** each page is read on the phone, offline. Existing documents are read gradually.
- Search finds what is written on the pages and shows the excerpt.
- The PDF lets you search and copy the text in any reader.
- View and copy the text of a page or the whole document, in Minimal and Pro.

## [0.5.0] - 2026-12-23

### Added
- **Digitalizar** (Scan) widget: one tap opens the camera directly.
- With **Sem reflexo** (No glare) on, choosing gallery images from the camera also combines the photos.

### Changed
- The home screen has the same layout in every app of the family: search at the top, list in the middle, and two buttons at the bottom ([ADR 0004](docs/adr/family/0004-three-usage-modes.md)).
- Importing from the gallery on the home screen is in Pro. In Minimal, the button remains in the camera.
- Pro: the Favorites filter is always visible.

## [0.4.0] - 2026-12-23

### Added
- **No glare:** take as many photos as you want of the same sheet, changing the angle slightly, and the app combines them into one page without glare. It works with the camera and gallery images, in Minimal and Pro.

### Changed
- New mode names: **Zen**, **Minimal**, and **Pro**. Each now has its own layout, identical across the family ([ADR 0004](docs/adr/family/0004-three-usage-modes.md)).
- Zen: the latest document in focus and the scan button.
- PDF, JPG, and Drive backups are named under the naming guide: `2026-12-23_contrato-de-locacao_v01.pdf`. The version goes up when the pages change.
- Repository files renamed under the naming guide and checked in CI ([ADR 0012](docs/adr/family/0012-specs-and-file-names.md)).

## [0.3.0] - 2026-12-23

### Added
- Three usage modes: **Ultra minimalist**, **Minimalist**, and **Advanced**.
- In "Vários itens" (Multiple items), you can photograph several tables in a row and review them all at the end.
- Light or dark theme chosen in the app, in addition to the system theme.

### Changed
- Rewritten in Kotlin and Jetpack Compose. Documents, settings, and the Drive backup are unchanged.
- Same base as the family's other apps: theme, components, outlined Lucide icons, and the **Ajustes** (Settings) screen ([ADRs](docs/adr/family/README.md)).
- New app icon.
- Existing users start in Advanced mode, with everything they had.

## [0.2.1] - 2026-12-22

### Changed
- The app is now called **Skan** (formerly ScanCam), following the family's naming standard. The internal identifier `br.luan.scancam` does not change, so the update installs over the previous version and keeps the documents.
- The folder suggested when setting up Google Drive becomes "Skan". Existing setups keep using the same folder.

## [0.2.0] - 2026-12-22

### Added
- Scanning several items in the same photo, from the camera or gallery, with a review before separating them.
- Folders, tags, favorites, search by name, folder, and tag, and a 30-day trash.
- Save the PDF to the phone and print.
- Optional Google Drive backup, in subfolders by date. The app now requests internet access because of it.

### Known limitations
- Touching items may be read as one; a white sheet on a nearly white table may be cropped into the text. Both can be corrected in the review.
- Restoring from Drive does not exist yet; the required index is already uploaded.

## [0.1.0] - 2026-12-22

### Added
- Capture with live edge detection, automatic shutter, and perspective correction.
- Multi-page documents, reordering, rotation, manual crop, and deletion with undo.
- Original, color, grayscale, and black-and-white filters, with shadow removal.
- Import from the gallery and sharing as PDF or JPG.

### Known limitations
- Detection fails when the sheet is almost the same color as the table; use the manual crop.
