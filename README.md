# Git Uploader

Native Android (Kotlin + Jetpack Compose) app that uploads a ZIP or folder to a GitHub repository as **one commit**
using the Git Data REST API. No third-party SDKs: org.json, HttpURLConnection, Android Keystore, SAF.

## Build

Open the folder in Android Studio (Ladybug or newer, JDK 17) and let it sync, or from a shell with the Android SDK installed:

```
gradle wrapper --gradle-version 8.9   # once, to generate ./gradlew
./gradlew assembleRelease
ls -l app/build/outputs/apk/release/
```

The release build is signed with the **debug key** so it installs for testing. Add your own signing config before publishing.

## Status: written, NOT yet compiled or run

This source was produced in an environment with no Android SDK and no access to Google's Maven, so it has **never been
compiled, installed or run**. Only static checks were done (bracket balance, grep for logging / token leaks / delete
endpoints). Expect to fix a few compile errors on first build, mostly Compose API signature drift.

None of the 15 verification items in the spec has been executed. In particular the **APK size has not been measured**.
A Compose + Material 3 app usually lands well above 1 MB even after R8 and resource shrinking, so the <1 MB target may
not be reachable with this stack. Measure `app-release.apk` and inspect it with Android Studio's APK Analyzer.

## Things to verify first (assumptions I could not test)

1. **PATCH on HttpURLConnection.** Android's HttpURLConnection can't send PATCH, so the branch update is sent as
   `POST` + `X-HTTP-Method-Override: PATCH`. If GitHub rejects that for `git/refs`, swap in a PATCH-capable transport.
2. **Empty repositories.** The Git Data API returns 409 on a repo with no commits, so the first commit is made with the
   Contents API (`PUT /contents/.gitkeep`) and the normal pipeline continues from there. That means an upload into a
   brand-new empty repo creates **two** commits (initial `.gitkeep`, then the upload). Every other upload is exactly one.
3. **Chunked blob upload.** Blob bodies are streamed with chunked transfer encoding so large files never sit in memory.
4. **Artifact / log downloads** follow GitHub's 302 to a signed URL and do not send the token to that host. Hosts are
   allow-listed (`github.com`, `*.githubusercontent.com`, `*.blob.core.windows.net`).

## Behaviour notes / deviations from the spec

- Executable bits are not preserved; every file is mode `100644`.
- "Skipped" for a picked **folder** counts an excluded directory (e.g. `node_modules`) as one item rather than walking
  and counting every file in it. For ZIPs the count is exact.
- Artifacts are saved through the Storage Access Framework (not DownloadManager, which can't do the authenticated
  redirect safely). Completion is announced with an in-app banner, not a system notification.
- Uploads run on coroutines tied to the app process; there is no foreground service, so Android may stop a very long
  upload if the app is backgrounded for long. A failed or cancelled upload never moves the branch (the ref update is the
  last step and is fast-forward only).
- Search filters loaded repositories and automatically fetches further pages while nothing matches.
- Activity log is in memory (cleared on sign-out), capped at 300 entries, and every line is passed through a redactor.

## Layout

```
app/src/main/java/com/gituploader/
  data/        ActivityLog
  model/       data classes
  network/     GitHubApi (retries, rate limits, streaming blobs, safe redirects)
  repository/  SessionRepository (token validation + storage)
  storage/     SecureStore (AES-256-GCM key in Android Keystore)
  upload/      ProjectScanner (ZIP/SAF, exclusions, path safety), UploadEngine (single-commit pipeline, delete-all)
  ui/          AppViewModel, DetailViewModel, App, theme/, components/, screens/
  utils/       formatting, validation, redaction, error mapping
```
