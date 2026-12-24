# Multi-source sync

## How it works
- Refresh all covers every enabled source; there is no source limit. Sources waiting longest go first.
- Six start at a time. One still running after 5 s gives up its place and carries on, within a 90 s budget.
- Each source saves its headlines as soon as it finishes. Pictures are filled in separately.
- A temporary failure is retried once. Stored articles are kept when a source fails.
- Cached pages are revalidated with ETag / Last-Modified.
- Home is one SQL query over all enabled sources, newest first, filtered before paging.
- A first folder such as `/bangla`, `/bengali`, `/en` marks a language edition. Editions are kept apart by
  address, and by headline script where the address is not enough.

## Limits
- Undated articles sort last. Future dates are replaced by the time first seen. A time without a zone is
  read as the device's zone.
- A page without a feed yields at most 16 new article pages per refresh.
- WorkManager's shortest interval is 15 minutes and Android may delay it or stop a run after about
  10 minutes. The next run starts with the sources that have waited longest.
- Pages that need JavaScript, logins or bot challenges are not read.

## Not yet verified
No Gradle build, device run or live website test has been done. Room, Compose and WorkManager code has
not been compiled with the Android toolchain.

## Check on a device
1. Push to GitHub; "Android CI" runs tests and lint and builds the debug APK.
2. Remove any source added earlier for either edition, then add `https://www.tbsnews.net/` and
   `https://www.tbsnews.net/bangla`.
3. For each: only that language, correct titles, pictures and dates, newest first, links open the same story.
4. Add at least 20 sources, tap Refresh all, and check Home is in time order with no repeats.
5. Repeat Refresh all offline: stored articles remain and failures are shown.
