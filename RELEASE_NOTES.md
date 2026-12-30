# Lowfreq 1.4.0

Release candidate — publish only after the signed APK passes verification.

- Restore the last queue, track, position, shuffle and repeat settings locally. Restores paused.
- Manage saved tracks and their storage usage from Settings; confirm individual removals.
- Sleep timer with 15, 30 and 60 minute options and a remaining-time display.
- Clear playback failures and a retry action.
- Stable Settings navigation, bounded scroll areas, and safer player artwork sizing.
- Refined theme label transitions that respect reduced motion.

## Before publishing

1. Run the Android release check, or run `bash scripts/prepare-release.sh` locally to build and sign.
2. Test scrolling to the Settings footer, screen-off timer, restored session, offline file removal, and error recovery on an Android device.
3. The preparation script verifies the version and existing signing certificate, then updates the APK, signature and website link together.
4. Commit the verified `docs/` changes, merge the release branch, publish tag `v1.4.0` with the signed APK, and verify the deployed download at https://lowfreq-mi.pages.dev.
