# Phase 9 audit

## Executed
Static script only: bracket balance, string references exist, English/Bengali key parity, XML well-formedness.
No compile, unit test, UI test, lint, debug build or release build was run.

## Fixed (found by reading code, not reproduced)
- Exported activity passed any incoming article id to navigation; ids are now validated.
- Cleartext traffic is now disallowed explicitly.
- Feed responses had no size limit; now 5 MB.
- Home filtering recomputed disabled sources per article; row mapping ran on the main thread.
- Some switches had no screen reader label.

## Security, by inspection
Feed URLs are HTTPS. PendingIntent is immutable. No WebView or logging calls. No secrets.
`allowBackup` is on by default, so reading history can be in device backups; set it to false if unwanted.
Dependency vulnerabilities: not checked.

## Open
- Articles are never pruned and Home loads all of them.
- Migrations are untested.
- Offline behaviour, contrast, font scaling, screen sizes, API 26 and current Android need device checks.
- Notification channel names may ignore the in-app language on Android 12 and lower.
- Profile before optimizing further (scrolling, memory, battery).

## Run
`./gradlew testDebugUnitTest connectedDebugAndroidTest lintDebug assembleDebug assembleRelease`
Release shrinking and signing are whatever your project already configures.
