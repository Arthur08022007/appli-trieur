# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Appli Trieur is a single-module Android app (Kotlin, Jetpack Compose) that moves photos and videos out of the phone's gallery into the app's private storage and sorts them into folders. minSdk 30, because `MediaStore.createDeleteRequest` needs it.

## Commands

```bash
./gradlew assembleRelease   # what CI runs; → app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug     # faster, no R8
./gradlew lint
```

- Use JDK 17, as CI does. The Gradle 8.14.3 wrapper does not run on JDK 25. The Android SDK must be set through `ANDROID_HOME` or `local.properties`.
- There are no tests and no test dependencies.
- Release builds use R8 with resource shrinking, so a working debug build does not prove that release works.
- CI (`.github/workflows/build.yml`) builds the APK on PRs and on pushes to `main`, and uploads it as the `appli-trieur-apk` artifact.

## The installed app holds the user's only copy

Imported originals are deleted from the phone, and cloud backup is deliberately disabled. Uninstalling the app or losing its database therefore destroys the media. As a result:

- **Schema changes need a real Room migration.** Bump `version` in `AppDatabase.kt`, add a `MIGRATION_x_y`, and never use `fallbackToDestructiveMigration`. Commit the schema JSON that KSP writes to `app/schemas/` (`2.json` was never committed).
- **The signing key must stay the same** so that a new APK updates the installed app. CI takes it from the `SIGNING_KEYSTORE_BASE64` and `SIGNING_PASSWORD` secrets. Local builds fall back to the debug key, so they cannot update an app installed from CI.
- **Never delete an original before its copy is verified.** `VaultRepository.import` returns `false` on any failure, and that original must then stay on the phone.
- Each user-visible change bumps `versionCode` and `versionName` in `app/build.gradle.kts`, in the same commit.

## Architecture

There is no DI framework. `TrieurApp` creates the `VaultRepository` and `DeviceMediaSource` singletons, and `AppNavigation` passes them to the screens. Screens collect the repository's Room `Flow`s directly; only the import screen has a ViewModel.

**Vault**: a media item is a row in the `media` table plus a file in `filesDir/vault` with a random UUID name. `VaultRepository` is the only place that changes the two together. The original name is kept in the row for restoring to the gallery.

**Unsorted items**: "Non classés" is not a row in `folders`; it is `folderId == null`. Navigation routes cannot carry null, so they use `UNSORTED` (-1), converted with `toRouteId()` / `toFolderId()`. Deleting a folder moves its media there. There are no foreign keys, so `deleteKeepingMedia` does this by hand, and a stale `coverMediaId` is handled by the `COALESCE` in `observeWithStats`.

**Import has two paths**, which both produce `DeviceMedia` and call `VaultRepository.import` but delete originals differently:

1. Gallery selection or whole album (`DeviceMediaSource`, MediaStore): everything is copied first, then the copied URIs go into `pendingDeletion`. `ImportScreen` launches a single `createDeleteRequest`, which Android asks the user to confirm. If they refuse, the copies stay in the app. `deleteLaunched` prevents a second request after rotation. The system Photo Picker is not used because its URIs cannot be deleted.
2. Any phone folder (`FolderSource`, Storage Access Framework tree URI, subfolders included): each original is deleted right after its copy, without a system prompt. `removeIfEmpty` then removes the folder only if no other files are left in it.

Both whole-album and phone-folder imports go into an app folder of the same name, matched case-insensitively by `folderNamed`.

**Links** are `media` rows with a non-null `url`. Their `fileName` is the favicon in the vault, or empty when there is none, so check it before calling `fileOf` (an empty name resolves to the vault directory itself). Links are excluded from restore, folder covers and the viewer. `addLink` inserts the row at once, then `SiteInfoLoader` fetches the title and favicon directly from the site; do not use a third-party favicon service, which would learn what the user stores. This is the app's only network use.

**Display order** inside a folder comes from `TYPE_ORDER` in `Dao.kt`: links, then videos, then WebM and GIF, then photos, newest first within each group.

## Conventions

UI text, code comments, commit messages and the README are in French. UI strings are written inline in the composables; `strings.xml` holds only the app name.
