# Inkora Project Memory & Permanent Rules

## 1. Mandatory Application ID (`com.shakti.inkora`)
- The app name is **Inkora**.
- The Android `applicationId` in `app/build.gradle.kts` **MUST ALWAYS** be:
  ```kotlin
  applicationId = "com.shakti.inkora"
  ```
- Never change `applicationId` to any other value (such as `shakti.snapedge`, `com.aistudio.*`, or any auto-generated remix ID) under any condition.
- If a remix, migration, or any external edit ever changes `applicationId` in `app/build.gradle.kts`, immediately change it back to `com.shakti.inkora`.
- Keep `namespace = "com.example"` unchanged so generated `R` classes and source packages remain intact.

## 2. Always Run `build.sh`
- After any code, resource, or configuration change, **always run `bash build.sh`** from the repository root.
- `build.sh` automatically:
  1. Verifies and enforces `applicationId = "com.shakti.inkora"` in `app/build.gradle.kts` before building (rewriting it automatically if anything changed it).
  2. Builds the release APK (`:app:assembleRelease`) signed exclusively with `my-release-key.jks` (alias `my-key`).
  3. Verifies the package name is `com.shakti.inkora` and verifies the APK signature with `apksigner`.
  4. Copies the single signed release APK to `/Inkora-release.apk`.
