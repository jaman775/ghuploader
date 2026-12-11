# GitHub Uploader

Android app for uploading a ZIP archive or a complete project folder to a GitHub repository.

## Features
- Personal access token sign-in (encrypted at rest with Android Keystore AES-GCM).
- Browse/search repositories and create public or private repositories.
- Upload ZIP files or folders; add/update or replace repository contents.
- Upload progress, cancellation request, retry last upload, and local upload history.
- Delete all repository files or delete a repository (explicit confirmation).
- Input validation: unsafe/duplicate paths, 40 MB per-file cap, 200 MB per-upload cap.
- GitHub Actions release APK build.

## Build
Requires JDK 17 and Android SDK 34.

```bash
gradle assembleDebug
gradle assembleRelease
```

A release APK is unsigned unless release signing environment variables are provided.

## Release signing
Set these environment variables before `gradle assembleRelease`:
- `ANDROID_KEYSTORE_PATH`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

For GitHub Actions, configure repository secrets:
- `ANDROID_KEYSTORE_BASE64` (base64-encoded keystore)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Without these secrets, Actions still builds an unsigned release APK for testing. Do not distribute an unsigned APK as a production release.

## GitHub token
Use a fine-grained PAT with access to the target repositories and the required repository contents/metadata permissions. Deleting repositories requires the applicable administration permission. Classic tokens may require `repo`, `delete_repo`, and `workflow` scopes when modifying workflow files.
