# SoftyFy Native Android App

Kotlin + Jetpack Compose + Media3/ExoPlayer. **WebView wrapper nahi.**

> Status: Phase 0 → Phase 6 local complete. Abhi tak push nahi kiya gaya.

## Backend

Koi backend change nahi. App sirf existing Worker client hai:

```text
App → https://softyfy-search.newapple10300.workers.dev → TryCloudflare → Termux Flask
```

`SET_ORIGIN_TOKEN` app me nahi hai. Termux scripts / watchdog / auto-update same rahenge.

## Open + build

1. Android Studio (Hedgehog ya naya) se `android/` folder open karein.
2. Gradle sync (wrapper already included).
3. Device / emulator select karein → **Run**.

CLI se:

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (package `com.softyfy.app.debug`)

Signed release APK (local keystore configured):

```bash
cd android
./gradlew testReleaseUnitTest assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

Release build uses R8 minify + resource shrink + v1/v2/v3 signing. HTTP request logging is disabled in release.

## Abhi kya kaam karta hai

- Bottom nav: Home / Search / Library / Together
- Persistent MiniPlayer + full Now Playing screen (scrubber, shuffle, repeat)
- Queue sheet: up-next list + tap to jump + long-press ☰ drag-reorder (service se real queue)
- Notification tap → Now Playing (`softyfy://now-playing`)
- Notification channel name + custom small icon (`ic_notification`)
- `/health` check + server version
- Static `version.json` se update check (new version milne par Home par note)
- Library: Favorites + Recently Played history (local DataStore), Now Playing me favorite toggle
- Reboot/app-reopen resume: last queue + track + position har 10s aur service stop par save, service start par restore
- Home Discover: Charts (Top/Trending), New Releases, Categories, Top Artists
- Search: `/search-all` se songs + artists + albums + playlists, grouped results
- Artist / Album / Playlist detail screens (existing endpoints se, full-screen overlay + Back)
- `/search?q=...` se quick song list (Home)
- Song play → `PlaybackService` (foreground)
- **Just-in-time stream resolution**: MediaItem me sirf placeholder + videoId; URL load ke waqt `ResolvingDataSource` se fresh `/get-stream`
- Wi-Fi → high stream, mobile → low stream (Now Playing me "Quality" toggle se force-low override)
- Short-lived URL cache + agle track ka pre-resolve (last ~30 sec)
- 300MB LRU `SimpleCache` for fewer rebuffers
- HTTP 403/expiry par ek baar invalidate + refetch, phir user-friendly error
- `WAKE_MODE_NETWORK` + noisy audio + audio focus → lock-screen reliability
- Notification + lock-screen controls (play/pause/next/prev)
- Headset media buttons (session active)
- Queue next/prev, shuffle, repeat, drag-reorder (repeat ONE: track end par same, explicit NEXT par next track — dono ke liye unit test)
- StreamResolver retry aur QueueManager.move() ke liye bhi unit test hai
- **Listening Rooms (Together)**: create/join/leave, 5-digit code, 2 listeners
- Room playback sync: queue + track + position + play/pause dono devices par
- Polling **sirf active room par**, background me 9s; expiry (404) par polling automatic band
- Version/actor based echo suppression (apna khud ka publish dobara apply nahi hota) + unit tests
- Stream URLs room me share nahi hote — har device khud `/get-stream` resolve karta hai

## Release signing + GitHub Releases (Phase 6)

100% free: signed APK directly from GitHub Releases (public repo Actions), no custom domain, no Play Store.

**Version single source of truth:** repo root `version.json` (`versionCode`, `versionName`, `notes`).
Gradle `versionCode`/`versionName` isi se aata hai aur in-app update check bhi isi file ko padhta hai.
Naya release: `version.json` me `versionCode` +1, `versionName` aur `notes` update karein.

**One-time signing key (local, repo ke bahar):**

```powershell
cd android
powershell -ExecutionPolicy Bypass -File .\scripts\create-release-keystore.ps1
```

Ye `%LOCALAPPDATA%\SoftyFy\softyfy-release.jks` banata hai (repo me nahi), aur gitignored
`android/keystore.properties` + `android/keystore-base64.txt` likhta hai.
Key/password ka backup rakhein — same key na ho to future APK updates install nahi honge.

**GitHub Actions secrets** (repo → Settings → Secrets and variables → Actions):

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | contents of `android/keystore-base64.txt` |
| `ANDROID_STORE_PASSWORD` | generated password |
| `ANDROID_KEY_ALIAS` | `softyfy` |
| `ANDROID_KEY_PASSWORD` | generated password |

**Publish:**

```bash
git add version.json
git commit -m "Android release v0.4.0-native"
git tag android-v0.4.0-native
git push origin main android-v0.4.0-native
```

Tag push `.github/workflows/android-release.yml` chalaata hai: `testReleaseUnitTest assembleRelease`,
`apksigner verify`, phir signed `SoftyFy-native.apk` ko GitHub Release par attach karta hai.
Phone par download karke install karein (Android 8.0 / API 26+; "Install unknown apps" ek baar allow karna pad sakta hai).

## Abhi kya nahi

- Device-level Phase 1 / Phase 4 / Phase 5 / release install exit testing (end me)

## Test (Phase 1 exit criteria)

1. Search karein → 5 songs me se koi play karein.
2. Screen lock karein → agla song apne aap chale.
3. Insta/WhatsApp me jayein → wapas aayein → gaana na ruke.
4. Headset se next/pause dabayein.
5. Notification tap karein → Now Playing open ho.
6. Call aayein → pause, call khatam → resume.
7. Wi-Fi par 20 minute auto-advance test.
8. Mobile data par wahi test — agar 403/IP-lock aaye to finding report karein (backend change nahi).

## Test (Phase 4 exit criteria)

1. Device A: Together → Create room → 5-digit code note karein.
2. Device B: same code se Join karein (dono 2/2 dikhein).
3. A par gaana play karein → B par wahi track/position/play-pause aaye (≤10s).
4. B se next/pause karein → A par reflect ho, aur feedback loop (dobara restart) na ho.
5. App background me jayein → polling chalti rahe (9s); Leave par polling band ho jaye.

## Test (Phase 5 exit criteria)

1. Now Playing me ♥ dabayein → Library → Favorites me song dikhe; dobara dabayein → hat jaye.
2. Koi song play karein → Library → Recently Played me dikhe.
3. Queue sheet kholein → long-press ☰ karke up/down drag karein → order badle, current track na ruke.
4. Playback ke dauran app band karke / phone reboot karke wapas kholein → queue, track aur position restore ho.
5. Notification me custom SoftyFy icon + channel name dikhe; tap par Now Playing open ho.
6. `version.json` me `versionCode` badhane par Home par update note dikhe.

## Test (Phase 6 exit criteria)

1. `.\gradlew testReleaseUnitTest assembleRelease` → BUILD SUCCESSFUL, `app-release.apk` signed.
2. `apksigner verify --print-certs app-release.apk` → signer CN=SoftyFy, SHA-256 digest match.
3. Phone par `app-release.apk` install karein → app khule, playback/notification/rooms kaam karein.
4. Git tag `android-v*` push par GitHub Actions green ho aur Release me signed APK download ho.

## Automated verification log (local)

Command: `.\gradlew clean testDebugUnitTest testReleaseUnitTest assembleDebug assembleRelease lintDebug lintRelease` → BUILD SUCCESSFUL.
- 17 unit tests (debug + release), 0 failures: QueueManager 6, StreamResolver 3, RoomSyncRules 4, DtoParsing 4.
- `lintDebug` + `lintRelease`: 0 errors (`android/app/lint.xml` me Media3 `@UnstableApi` opt-in; baaki sirf dependency-version warnings).
- Release APK `apksigner verify` pass; `aapt`: `com.softyfy.app`, minSdk 26, targetSdk 35, `usesCleartextTraffic=false`, media playback foreground service.
- Release DEX me `SET_ORIGIN_TOKEN` nahi; fixed Worker base + tunnel header + static version URL + `softyfy://` deep link present.
- Read-only backend smoke: `/health`, `/charts`, `/categories`, `/new-releases`, `/search`, `/search-all`, `/get-stream` → 200; high+low stream URL mila; alag public IP se stream URL 206 (IP-lock abhi observe nahi hua; Wi-Fi/mobile device test baaki).
- `version.json` ka raw GitHub URL abhi 404 hai (push nahi kiya gaya); app isse ignore karta hai, crash nahi karta.
