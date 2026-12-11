# Git Uploader
GitHub-inspired dark Android app (Jetpack Compose, Material 3).

## Features
- Sign in with a GitHub personal access token (stored encrypted via Android Keystore)
- Repositories list + search, repo detail: Branches, Commits, Issues, Pull requests, Actions, Releases
- Upload files, a folder, or a ZIP (extracted) to any repo — commit directly, to a new branch, or open a pull request
- Create issues, pull requests (with branch pickers and draft option) and publish releases
- Activity feed, organizations, notifications, profile

## Token scopes
`repo`, `workflow`, `notifications`, `read:org` (the login screen links to a pre-filled token page).

## Build
    ./gradlew assembleDebug
    ./gradlew assembleRelease     # signed if KEYSTORE_* env vars are set

## GitHub Actions
- `android-ci.yml`: lint, tests and debug APK on every push / PR.
- `release.yml`: push a tag like `v1.0.0` to publish a release APK.
  Secrets: KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.

## Layout
- `data/` GitHub REST client, token store, upload sources
- `ui/theme`, `ui/components` design system
- `ui/screens` feature screens
