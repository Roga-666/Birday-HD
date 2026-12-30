# Birday HD 1.0.0

An independent Android fork of [Birday](https://github.com/m-i-n-a-r/birday), based on upstream commit `7b7f8df0c4bf0618d54bca20527445b79be839af` (fetched December 30, 2026). Upstream credits and GPLv3 licensing remain in README.md and LICENSE.md. Application ID: `com.roga.birdayhd`. Minimum Android version: 8.0.

## HD changes

- Reads the current Android aggregate-contact photo with the high-resolution flag. Notifications request up to a 1024px square and never upscale. The DB keeps only compressed 450px previews.
- Updates contact-backed names, birthdays, birth-year visibility and images in place, using Android lookup URIs and event data IDs. Duplicate names are not used as identity. A recreated event row is relinked only when there is one candidate of its type on both sides.
- On launch, when returning to the app, every 24 hours (subject to Android background limits), and immediately before notification generation, sync linked events. "Automatically add new contact events" controls whether the app also adds new contact events.
- Settings → Import/export → Sync contacts now. "Link older imported birthdays" is an explicit repair path for legacy backups: uniquely matching name, type and month/day can be linked and corrected; ambiguous events are left untouched. Review ambiguity manually. Legacy provenance cannot be inferred reliably, so no unlinked record is silently overwritten.
- Notes, favorites, manually created events and explicitly selected custom photos are preserved. Long-press a custom event photo in Details to restore the live contact photo.
- Missing contact links retain the saved event. Permission revocation keeps cached data. Contact photos, events and sync processing stay on-device.
- Settings → Notifications → Resend today's birthday notifications. This requests the normal current-day birthday reminders, respects favorite and image settings, uses stable notification IDs, avoids duplicate active notifications, and never changes future scheduling or sends early/milestone reminders.

## Build and test

Requires JDK 21 for Gradle, JDK 17 for compilation, and the Android 37 SDK/build tools. Run:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Do not use the development signing key as a production release key. For ongoing distribution, the signed release workflow uses a permanent encrypted GitHub Actions secret and validates the certificate and application ID before publishing. Do not expose the release key.

To publish the next official release: increase `versionCode` and `versionName` in `app/build.gradle.kts`, commit to master, then run **Actions → Signed Android release → Run workflow** with the matching tag (for example, `v1.0.0`). The workflow refuses to overwrite existing releases and publishes the signed APK plus SHA-256 checksum. Never replace the signing key for ordinary updates.

A previously installed debug APK must be backed up and uninstalled before installing the first official signed release. The original Birday app can remain installed separately.

## Manual verification on an Android device

1. Install HD independently of Birday and grant Contacts and Notifications permissions.
2. Create two test contacts with identical names and the same birthday; verify they remain distinct. Set a high-resolution photo, import, and make a second photo change in Android Contacts.
3. Correct a linked contact birth year and confirm its local event ID, favorite and notes remain unchanged, and that age is correct. Change the month/day and verify the next date. Remove and restore the year.
4. Set an explicit custom photo; after changing the contact photo again, verify the custom image remains. Long-press the image to restore the contact picture.
5. Set a birthday to today, dismiss its reminder, and use Settings → Notifications → Resend today's birthday notifications. Verify current photo and age, then press once more without dismissing to check that the existing notification is updated, not duplicated.
6. Test both grouped and ungrouped reminders, hidden images, ignored events and favorites-only. Verify resend does not post upcoming events or change the scheduled daily reminder.
7. Revoke Contacts access or delete a linked contact; verify the saved event remains. Restore permission and sync. Test a legacy backup using the opt-in linking action; ambiguous matches must remain untouched.

See upstream LICENSE.md for license terms. No private contacts or personal screenshots are included in this project.
