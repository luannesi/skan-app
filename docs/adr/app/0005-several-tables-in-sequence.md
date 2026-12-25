# 0005. Several tables in a row, with review at the end

**Status:** Accepted · **Date:** 2026-12-23

## Context

In "Vários itens" (Multiple items), each photo opened the review and closed the camera. Anyone with many photos to scan had to start over at each table.

## Decision

The camera stays open and counts the photos. The review shows one at a time, with the option to skip, and warns before discarding.

## Consequences

The photos stay in the app's temporary storage until the review. If the user closes the app first, they are deleted on the next launch.
