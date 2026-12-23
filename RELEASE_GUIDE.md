# Release guide
Requirements checked 23 December 2026. Recheck in Play Console before submitting.

## Before building
- Set `compileSdk = 36` and `targetSdk = 36` (required for new apps and updates since 31 August 2026).
  Your Android Gradle Plugin must support API 36. Then retest back navigation and edge-to-edge.
- Replace the placeholders in `res/values/publisher_info.xml`; host PRIVACY_POLICY.md at a public URL.
- Set up signing as in docs/RELEASE.md (use it as the upload key with Play App Signing).

## Build the bundle
```
./gradlew testDebugUnitTest connectedDebugAndroidTest lintRelease bundleRelease
jarsigner -verify app/build/outputs/bundle/release/app-release.aab
```
Expected: `app/build/outputs/bundle/release/app-release.aab`. Confirm applicationId `com.newsflow.app`,
versionCode (higher than any earlier upload) and versionName.

## Testing
1. Internal testing: upload the AAB, add testers, share the opt-in link.
2. Personal developer accounts created after 13 November 2023 also need a closed test with at least 12 testers
   opted in for 14 consecutive days before applying for production access.

Tester steps: install from the link; refresh; open an article; bookmark, follow, search and filter; turn on alerts;
switch language and theme; try airplane mode. Report device, Android version and steps.

## Release notes (1.0.0)
First release: publisher RSS headlines, search and filters, bookmarks, optional alerts, English and Bengali interface.

## Known issues
- All feeds are English; the Bengali news filter is empty.
- Many articles are Uncategorized.
- Stored articles are never pruned.
- No in-app reading history deletion.

## Play Console tasks
- [ ] Privacy policy URL
- [ ] News and magazine declaration: aggregator, with a public contact page
- [ ] Data safety: the code sends nothing to the developer. Check how Google's definitions treat requests to
      publisher and image servers, and check any SDK you added, before answering
- [ ] Content rating questionnaire (news may cover violence and other mature events)
- [ ] App access: no login needed. Ads: none. Target audience: choose honestly
- [ ] Listing text, icon, feature graphic, at least two phone screenshots
- [ ] Countries, pricing, testing tracks, production access

## Needs human or legal review
- **Permission to use each feed and publisher name.** Many RSS terms allow personal, non-commercial use only,
  and The New York Times has objected to an app preloading its feed before. Get written permission or
  remove the source before publishing.
- The name "NewsFlow": check for trademark and store conflicts.
- Privacy policy and Data safety answers.
