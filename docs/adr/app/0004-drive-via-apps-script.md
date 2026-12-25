# 0004. Google Drive backup through the user's Apps Script

**Status:** Accepted · **Date:** 2026-12-23

## Context

The Drive API would require registering and verifying the app with Google, plus a sign-in screen.

## Decision

The app uploads to an Apps Script that runs in the user's own account, protected by a key generated on the phone. It is off by default.

## Consequences

There is no server or credential of ours. Setup takes five steps, which is why it is in Pro mode. The Drive API terms restrict app backups: confirm with Google before publishing to a store.
