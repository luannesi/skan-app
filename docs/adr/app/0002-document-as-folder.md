# 0002. A document is a folder, with the original kept

**Status:** Accepted · **Date:** 2026-12-23

## Context

Crop, rotation, and filter are adjusted after the photo, and the app already has documents stored by earlier versions.

## Decision

Each document is a folder under `files/docs`, with `doc.json`, the original photo of each page, and the finished page. The format and the identifier `br.luan.scancam` are the same as in the Java versions. There is no database.

## Consequences

Every adjustment starts from the original, without loss. It takes more space than storing only the result. Changing the format requires still reading the old one, and a test covers this.
