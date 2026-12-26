# Releasing an update

AirLink asks GitHub for the latest release each time it starts, and when someone taps Settings > Updates. If that version is newer, it offers to download it. Android asks before it installs.

1. Change `appVersion` in `app/build.gradle.kts`, for example to `1.2.0`.
2. Write what is new in `docs/RELEASE_NOTES.md`. People see this text in the app, so keep it short and start each line with `- `.
3. Commit, push, then push a tag with the same version:
   ```bash
   git tag v1.2.0
   git push origin v1.2.0
   ```

`.github/workflows/release.yml` runs the tests, builds and signs the APK, and publishes it. A release that is marked as a draft or pre-release is not offered to anyone.

## Signing

Android only installs an update that is signed with the same key as the installed app. **If the key is lost, nobody can update without reinstalling and losing their history**, so keep a backup of it.

The workflow reads the key from these Actions secrets: `AIRLINK_KEYSTORE_BASE64`, `AIRLINK_KEYSTORE_PASSWORD`, `AIRLINK_KEY_ALIAS` and `AIRLINK_KEY_PASSWORD`.
