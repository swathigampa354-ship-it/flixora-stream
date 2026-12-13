# Testing results

Build under test: CI run **49060554776**, commit `0e20e8f`, APK
`flixora-debug-apk` artifact 16653228102, sha256
`3515af7410afd510b8d3b023f340c632b529ca41210ea72cb4c4be2485f36650`.

**Read this first:** the environment has no `/dev/kvm` and no attached device,
so **no on-device playback test was performed**. Everything below is either a
compile/test result, a server-side API verification, or a browser-level probe.
Each row states which it is.

## 1. Build and static verification — CI, automated

| Check | Result | Kind |
|---|---|---|
Compile `:app:compileDebugKotlin` | passes, 0 errors | CI
Unit tests `:app:testDebugUnitTest` | 25 tests across 4 classes, 0 failures | CI
`lintDebug` | **0 errors**, 24 warnings | CI
`assembleDebug` | BUILD SUCCESSFUL | CI
`assembleRelease` | BUILD SUCCESSFUL (unsigned/minified off) | CI
Credential-leak gate | pass — no `ghp_`, JWT, `wyzie-` or secret names in sources | CI
Worker TypeScript `tsc --noEmit` | pass | CI
Worker unit tests | **42 passed** (34 existing + 8 new provider-registry tests) | CI
Worker bundle dry-run | 40.6 KiB | local

## 2. Catalogue — live API verification

Verified against `https://flixora-api.uberfor361.workers.dev` (deployed
2026-12-12):

| Route | Result |
|---|---|
`/health` | `{status:"ok",service:"flixora-api"}` |
`/v1/config` | `tmdbConfigured: true`, `wyzieConfigured: true` |
`/v1/movies/trending` | 20 results (Avengers: Doomsday, Bad Day, Dune: Part Three) |
`/v1/tv/popular` | 20 results |
`/v1/tv/1399` | Game of Thrones, 9 seasons |
`/v1/tv/1399/season/1` | 10 episodes |
`/v1/search?q=naruto` | 20 results |
`/v1/discover?type=tv&with_genres=16` | 20 results (anime rail source) |
`/v1/subtitles?id=1399&type=tv&season=1&episode=1` | 271 tracks, playable SRT URLs |
`/v1/anime/trending` | **403 from AniList** — manual block of Cloudflare egress |
`/v1/providers` | `{providers: [], policyVersion: 2}` (no allowlist set) |

## 3. Playback — what was and was not tested

| Feature | Status | Basis |
|---|---|---|
ExoPlayer engine construction, HLS/DASH/MP4 source building, track collection, quality ceiling, external subtitles | **not device-tested** | code review + compile only |
Embedded WebView engine (allowlist, probe script, cookie policy) | **unit-tested at the policy level**, not rendered on device | `ProviderManagerTest` (allowlist, no-JS-bridge assertions) |
Demo HLS stream reachable | **verified** | HTTP 200, valid `#EXTM3U` master with multi-bitrate variants |
Demo MP4 stream reachable | **verified** | HTTP 200 (the previous Google-bucket URL now returns 403 and was replaced) |
Provider hosts playable | **6 of 10 fail** — see `PROVIDER_COMPATIBILITY.md` | Chromium probe, Android UA |
Provider failover / "Try another source" UI | **not device-tested** | compile + code path review |

## 4. Honest list of untested claims

These were implemented and compile, but I could not execute them on a device:

- Video actually rendering and playing audio.
- Seeking, resume-from-progress, Continue Watching round-trip.
- Fullscreen / landscape / immersive-mode transitions.
- Picture-in-picture.
- Subtitle rendering and synchronisation.
- Network failure recovery during playback (airplane mode, mid-stream drop).
- Cold-start stability, rotation, backgrounding.

Any one of these could still be broken. They are stated as implemented, not as
verified.

## 5. How to close the gap

On a machine with a device or an emulator:

```bash
adb install -r flixora-2.0.0-debug.apk
adb logcat -s FlixoraPlayback:V MediaCodec:E ExoPlayerImpl:E
```

With the Worker's `PROVIDER_ALLOWLIST` unset, tap any title → Play. Expected
result: the debug demo stream plays, because `BuildConfig.DEBUG` is true.
That exercises the player, resume, tracks and subtitle plumbing end to end
without needing a licensed source.
