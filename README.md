# s-apps

Personal Android apps built to replace the stock apps on GrapheneOS.
Kotlin, Jetpack Compose and Material 3, all sharing one design system.

## Apps

| App | Module | Package | Status |
| --- | --- | --- | --- |
| Clock | `apps/clock` | `io.github.appsbys.clock` | Alarms, timer, stopwatch |
| Notes | `apps/notes` | `io.github.appsbys.notes` | Notes with search, pinning, sharing (Room) |
| Files | `apps/files` | `io.github.appsbys.files` | File manager: browse, copy, move, rename, delete, share |
| Gallery | `apps/gallery` | `io.github.appsbys.gallery` | Photos and albums, zoomable viewer, video, share, trash |
| Recorder | `apps/recorder` | `io.github.appsbys.recorder` | Voice recorder (m4a), pause/resume, works with the screen locked |
| PDF | `apps/pdf` | `io.github.appsbys.pdf` | PDF viewer: zoom, go to page, recent files, share (on-device PdfRenderer) |
| Calculator | `apps/calculator` | `io.github.appsbys.calculator` | Exact decimal math, scientific functions, live result, history, copy/paste |
| Music | `apps/music` | `io.github.appsbys.music` | Music player: songs, albums, artists, folders, queue, background playback (Media3) |
| Contacts | `apps/contacts` | `io.github.appsbys.contacts` | Contacts: search, A–Z index, favorites, edit, call/SMS/email, vCard import/export |
| Tools | `apps/tools` | `io.github.appsbys.tools` | Flashlight with brightness and Quick Settings tile, compass, bubble level |
| Calendar | `apps/calendar` | `io.github.appsbys.calendar` | Month, week, day and agenda views, reminders, device-local calendars, .ics import/export |

## Structure

```
core-design/      Shared theme: colors (with dynamic color), typography, shapes, icons
apps/clock/       Clock app
apps/notes/       Notes app
apps/files/       Files app (needs "All files access")
apps/gallery/     Gallery app
apps/recorder/    Recorder app
apps/pdf/         PDF viewer
apps/calculator/  Calculator app
apps/music/       Music player
apps/contacts/    Contacts app (device-local contacts, vCard import/export)
apps/tools/       Flashlight, compass and level
apps/calendar/    Calendar app (device-local calendars, reminders, .ics import/export)
```

Every app depends on `:core-design` and wraps its UI in `SAppsTheme { ... }`,
so all apps look and feel the same. To add an app, create `apps/<name>/`, copy
`apps/clock/build.gradle.kts` as a starting point and add `include(":apps:<name>")`
to `settings.gradle.kts`.

UI strings live in `res/values/strings.xml`. To add Spanish, create
`res/values-es/strings.xml` with the same keys.

## Building

Requires JDK 17 and the Android SDK.

```
./gradlew :apps:clock:assembleDebug
```

Debug builds use the package suffix `.debug`, so they can be installed next to a release build.

## Releases

Every push to `main` builds debug APKs (see the Actions tab, artifact `debug-apks`).

Signed releases are published from the Actions tab: **Release > Run workflow**,
type the app (e.g. `clock`) and the version (e.g. `0.1.0`). Alternatively push a
tag named `<app>-v<version>`:

```
git tag clock-v0.1.0
git push origin clock-v0.1.0
```

The workflow builds the signed APK and attaches it to a GitHub Release titled
`Clock 0.1.0`. The `versionCode` is derived from the version (`MAJOR*10000 + MINOR*100 + PATCH`).

### Signing key (one time)

Create a keystore locally and **keep a backup**: if it is lost, installed apps
can't be updated and must be reinstalled.

```
keytool -genkeypair -v -keystore release.jks -alias release \
  -keyalg RSA -keysize 4096 -validity 36500
base64 -w0 release.jks > release.jks.b64
```

Then add these repository secrets (Settings > Secrets and variables > Actions):

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | contents of `release.jks.b64` |
| `SIGNING_STORE_PASSWORD` | keystore password |
| `SIGNING_KEY_ALIAS` | `release` |
| `SIGNING_KEY_PASSWORD` | key password (same as the keystore password if you pressed Enter) |

### Installing with Obtainium

Add an app with the URL of this repository. Because several apps share the
repo, set **Filter release titles by regular expression** to the app name, for
example `^Clock `. Obtainium then only tracks that app's releases.
