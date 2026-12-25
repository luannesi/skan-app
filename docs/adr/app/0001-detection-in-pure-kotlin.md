# 0001. Detection in pure Kotlin, without an external library

**Status:** Accepted · **Date:** 2026-12-23

## Context

The app must find the edges of a sheet live and separate several items in one photo. OpenCV and Google's document scanner solve part of this, but the former greatly increases the package size, and the latter depends on Google Play and does not separate several items.

## Decision

Keep our own algorithms (Hough transform, table color model, and gradient fitting) in the `visao` module, in pure Kotlin. The migration from Java was verified on 90 synthetic photos, with identical corners and filters.

## Consequences

The app stays small and works without internet access or Google services. In exchange, improving detection is our own work; the tests enforce a minimum hit rate, so a change cannot degrade the result unnoticed.
