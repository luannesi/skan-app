# 0006. Several photos of the same sheet against glare

**Status:** Accepted · **Date:** 2026-12-23

## Context

On glossy paper, printed photos, or laminated documents, glare erases part of the text. No filter can recover what the photo does not contain.

## Decision

The user takes several photos of the same sheet, changing the angle slightly, and the app combines them into one page (`visao/Reflexo.kt`):

1. Finds the sheet in each photo and rectifies a small version.
2. Aligns the photos by content, with normalized cross-correlation in blocks and a robust homography. A photo that does not match is left out.
3. Uses the photo with the least glare as the base and takes from the others only the regions with glare.
4. Blends at full size, one photo at a time, to accept any number without running out of memory.

If the photos do not match, the first one is kept. The result becomes the page's original, with a margin to readjust the crop; the individual photos are deleted.

## Consequences

Measured on simulated photos, with 4 pages and 5 typefaces: with 3, 5, or 7 photos, the damaged part of the sheet dropped to 0%. With two, 0.8% to 1.6% remained, where the two reflections overlap. That is why the app suggests at least three.

It assumes flat paper: a strongly curved sheet may show a visible seam. It still has to be measured with real photos.
