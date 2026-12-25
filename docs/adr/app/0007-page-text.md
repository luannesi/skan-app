# 0007. Page text

**Status:** Accepted · **Date:** 2026-12-24

## Context

Search found only the document name, and the PDF was an image: nothing could be searched or copied.

## Decision

- Once finished, each page is read on the phone with ML Kit, with the model bundled in the app. The image does not leave the device for this.
- The text is stored next to the page (`id_version.txt`), with the position of each word. If the crop or filter changes, the page is read again.
- Reading runs in a separate queue and yields to page preparation. Old documents are read gradually when the app opens.
- The PDF carries the text over the image, invisible, with each word in its place and at its width.

## Consequences

The app grows by a few megabytes. Handwriting and badly creased paper produce errors. The PDF uses the common Western encoding; letters from other alphabets become question marks in the text layer.

ML Kit sends usage statistics to Google by default; the service that sends them was removed from the app. Klip made the same choice (its ADR 0004).
