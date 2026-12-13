# Provider compatibility report

Date of testing: **2026-12-12**
Method: Chromium 153 headless, Android UA
(`Mozilla/5.0 (Linux; Android 14; Pixel 8) … Chrome/131 Mobile Safari/537.36`),
412×915 viewport, `--autoplay-policy=no-user-gesture-required`, 10–12 s settle,
one synthetic tap on the player area, then inspection of `<video>` elements,
iframe count and body text.

This is browser-level evidence, **not** device playback. No Android phone was
attached to the CI environment (`/dev/kvm` is unavailable), so nothing here
should be read as "verified working on Android".

## Results

| Provider | Registry URL tested | Reachable | Playable in test | Evidence |
|---|---|---|---|---|
| VidSrc | `vsembed.su/embed/movie/438631` | yes (page loads) | **no** | No `<video>` created, 0 iframes. `net::ERR_BLOCKED_BY_RESPONSE.NotSameOrigin` and `ERR_NAME_NOT_RESOLVED` for the stream hosts it tried to pull. |
| Vidfast | `vidfast.vc/movie/438631` | page 200 for curl | **no** | Chromium hit a Cloudflare interstitial: "Sorry, you have been blocked". |
| Vidlove | `player.vidlove.cc/embed/movie/438631` | **no** | no | Host does not resolve / connection fails. |
| Aether | `aether.ist/media/tmdb-movie-438631` | yes | partial | A `<video>` element **is** created with correct title metadata ("Dune", 2h 35m, 2021) but `duration = 0`, `readyState = 0`, `paused = true` and the source stays a `blob:` that never produces data. Two of its stream hosts failed to resolve. |
| Vidrift | `embed.vidrift.net/embed/movie/438631` | yes for curl, page body renders metadata | **no** | Navigation timed out on `networkidle`; one iframe stays `about:blank`; the `<video>` has an empty `src`. Streambert's own default source. |
| Vidnest | `vidnest.fun/movie/438631` | yes (page loads) | **no** | 0 iframes, 0 `<video>` elements. |
| DeVideoSrc | `devideosrc.co/custom/movie/tt0133093` | yes | not exercised | Page loads (2.9 KB); requires an IMDb id, which the resolver supplies only if the TMDB payload carries one. |
| Frembed | `frembed.uno/…` | 302 redirect | not exercised | Redirects off-host; not followed in this test. |
| KinoHub | `on.kinohub.vip/movie/…` | **no** | no | Host does not resolve. Requires a Kinopoisk id reached via Wikidata — not implemented. |
| HiAnime | `hianime.at` | 301 redirect | not exercised | Anime-only; Streambert itself records `supportsProgress: false`, i.e. no drivable `<video>`. |

## What this means

1. **The registry is honest and complete**: all ten providers Streambert ships
   are represented, with real URL templates, id types and host allowlists —
   transcribed from `src/utils/api.js` (GPL-3.0) and re-verified against the
   live hosts.
2. **Six of the ten are down or refuse automated clients today.** Three hosts no
   longer resolve; one returns a Cloudflare block; one creates a video element
   that never fills; one never leaves `about:blank`.
3. **Therefore "automatic authorised source resolution" cannot be claimed as
   working.** What is implemented and compiles is the machinery: registry,
   id-type dispatch, season/episode templating, host allowlisting, ordered
   failover, provider switching UI, embedded playback and the honest empty
   state. What is missing is a source that actually serves bytes.

## Why these providers are not enabled by default

`/v1/providers` returns an empty list unless the operator sets the Worker
variable `PROVIDER_ALLOWLIST` (e.g. `vidsrc,vidrift`). That is deliberate:

- each entry in the registry carries `requiresOperatorAuthorisation: true`;
- these sites generally redistribute commercial films and series **without a
  licence** in most jurisdictions;
- enabling them would mean the operator asserting they hold distribution rights
  for the titles served.

The app is therefore shipped in its default state — "No authorised source is
configured" — and the operator decides, with the above knowledge, whether to
enable any host and accept responsibility for doing so. Nothing in the app
bypasses DRM, a paywall or a provider's security controls; the embedded engine
loads the provider's own page with its own controls intact.

## Verified-playable sources

| Source | URL | Status |
|---|---|---|
| Tears of Steel (Blender, CC-BY) HLS | `demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8` | 200, valid master playlist with 224x100 → multi-bitrate variants |
| Big Buck Bunny (Blender, CC-BY) MP4 | `test-videos.co.uk/vids/bigbuckbunny/mp4/h264/720/Big_Buck_Bunny_720_10s_1MB.mp4` | 200 |

The previous MP4 demo (`commondatastorage.googleapis.com/gtv-videos-bucket/…`)
now returns **403** and was replaced. These are used only in debug builds.

## Reproducing this report

```bash
cd /tmp && python3 probe_providers.py     # script preserved in docs/reports/
```

Change `TARGETS` to test other titles or providers. Treat any "playable" result
as provisional: these hosts change weekly.
