# 0003. Camera with camera2

**Status:** Accepted · **Date:** 2026-12-23

## Context

CameraX is the more common choice today, but the Java version already used camera2 with preview, full-size photo, light, and automatic capture.

## Decision

Keep camera2 in a single class (`camera/Camera.kt`), separate from the screen and from the decision of when to take the photo.

## Consequences

No additional dependency. If a problem appears on some device, switching to CameraX is limited to that class.
