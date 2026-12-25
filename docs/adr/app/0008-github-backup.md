# 0008. Backup of documents to GitHub

**Status:** Accepted · **Date:** 2026-12-24

## Context

The Google Drive backup takes five steps to set up ([0004](0004-drive-via-apps-script.md)). The family gained a shared GitHub backup ([family ADR 0015](../family/0015-github-backup.md)).

## Decision

Each document is stored under `documentos/` as a searchable PDF, or as a JPG if it is a single photo. An index stores titles, folders, and tags. The Drive backup remains as an alternative.

## Consequences

The result is stored, not the original photos: the crop cannot be redone from the backup. The repository grows with each version, because GitHub keeps them all.
