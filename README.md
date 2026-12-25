# Skan

Scans documents with the camera and keeps everything on the phone. Android app in Kotlin and Jetpack Compose, from the same family as Klip, Nyte, Lyst, and Tawk.

**[Download the APK](https://github.com/luannesi/skan-app/releases/latest/download/skan.apk)** · [All releases](https://github.com/luannesi/skan-app/releases)

The user interface is in Brazilian Portuguese. Labels are quoted below as they appear in the app, with a translation.

## Features

- Finds the edges of the sheet live and takes the photo by itself when the sheet is still, page after page.
- **Vários itens** (Multiple items): one photo of a table with several sheets or photographs becomes one image per item. You can photograph several tables in a row and review everything at the end.
- **Sem reflexo** (No glare): combines as many photos of the same sheet as you want, taken from slightly different angles, into one page without glare.
- Corrects perspective, removes shadows, and applies a color, grayscale, or black-and-white filter.
- **Reads the text on the pages** on the phone: search finds what is written, you can copy it, and the PDF is searchable.
- Shares as PDF or JPG.
- Backs up to your own private GitHub repository or Google Drive folder, if you turn it on.

The original is always kept: crop, rotation, and filter can be redone without loss.

## Usage modes

New installs start in **Minimal**. Switch modes in **Ajustes** (Settings); switching erases nothing.

| | Zen | Minimal | Pro |
|---|---|---|---|
| Home screen | The latest document | Search and documents by day | Plus favorites and folders |
| Buttons | Scan | Multiple items and Scan | Multiple items and Scan |
| Top bar | Settings | Settings | Import from gallery, and Settings |
| Camera | One sheet at a time | No glare and gallery | Plus manual shutter |
| Document | Crop and PDF | Image filters, JPG, and page order | Tags, printing, saving to the phone, and Google Drive backup |

The **Digitalizar** (Scan) widget works in every mode.

## Install

Download the APK above, open it on Android, and allow installing from this source.

## How multiple items works

1. Models the color of the table, with smooth lighting variation, from the edge of the photo.
2. Separates the regions that differ from the table or have an outline stronger than its texture, in three passes.
3. Fits a quadrilateral to each region and checks whether its sides have a real edge; touching items are cut at the seams, the edges or gaps that cross the block from end to end.
4. Discards duplicates and numbers the items in reading order.
5. Each item becomes its own original, with a 5% margin for readjustment. Photographs get no filter; paper gets the color filter.

## Structure

| Folder | Role |
|---|---|
| `visao` | Edge detection, filters, and PDF, in pure Kotlin. The tests use synthetic photos with known corners |
| `app` | Documents (`Biblioteca`), page preparation (`Motor`, `Fotos`), camera, Drive backup (`Nuvem`), and screens (`ui`) |
| `familia` | Shared base of the five apps: theme, components, icons, and Settings |

## Measuring detection

The tests check a sample. To generate the full set (60 sheets and 30 tables, with ground truth):

```bash
python3 visao/ferramentas/gerar-fotos.py /tmp/fotos
python3 visao/ferramentas/gerar-mesas.py /tmp/mesas
node ferramentas/testar-drive.js   # checks the Google Drive script
```

In a measurement on simulated images, 108 of 120 sheet detections and 142 of 155 items were correct. The failures were dark sheets on a dark table and cards of the same color as the table. Real photos may give different results.

## Development

JDK 21 and the Android SDK. Kotlin and Jetpack Compose, on the same base as the family's other apps.

```bash
./gradlew ktlintCheck testDebugUnitTest   # style and tests; screenshots in app/build/screenshots
./gradlew :app:assemblePrevia              # optimized build, the one published in releases
```

## Documentation

- [Family decisions](docs/adr/family/README.md) and [decisions for this app](docs/adr/app/README.md)
- [CONTRIBUTING.md](CONTRIBUTING.md): workflow, commits, new screens, and shared base
- [project-status.md](project-status.md): status and open items
- [CHANGELOG.md](CHANGELOG.md): what changed in each version
- [docs/apk-signing.md](docs/apk-signing.md): signing key and publishing

## Authorship

Luan Nesi, with Claude (Anthropic) as co-author.
