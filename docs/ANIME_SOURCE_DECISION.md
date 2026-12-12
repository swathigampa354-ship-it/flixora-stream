# Anime source decision — AniList is unreachable from the Worker

**Status:** decided, implemented. Anime ships from TMDB's Animation genre.

## What we tried

| Attempt | Result |
|---|---|
| Worker → `https://graphql.anilist.co` (original code) | `403` |
| Same, with a browser-like `User-Agent` and `Origin: https://anilist.co` | `403` |
| Direct request from a non-Cloudflare host to the same query | `200`, valid JSON |
| Worker → AniList via a diagnostics probe | `403 {{"message":"You have been manually blocked. Please come to the principal's office."}}` |
| Worker → Jikan (`api.jikan.moe`, MAL mirror) | connection never completes — egress blocked/timed out |
| Worker → Kitsu (`kitsu.io/api/edge`) | `200` — reachable, kept as a documented option |
| Worker → TMDB `discover/tv?with_genres=16` | `200`, 20 real anime titles |

The 403 body is AniList's own text and states the block is manual and applies to
the requesting IP range. Cloudflare Workers egress from shared Cloudflare IPs, so
this is a platform-level block against Cloudflare, not a header, quota or
credentials problem. It cannot be fixed client-side.

## About the AniList "API client"

The AniList settings page (`Settings → Developer → Create New Client`) creates an
**OAuth client** (client id + secret + redirect URL) for apps that sign users in
and then act on their behalf — reading/updating *a user's* lists.

Flixora has no accounts and no user lists (explicit product requirement), and the
AniList **GraphQL API is public and unauthenticated**: `https://graphql.anilist.co`
accepts POSTs with no key or token at all. There is therefore **nothing to obtain**
from that page that would unblock data fetching. Registering a client would add a
secret to guard without changing a single response.

## Decision

- Anime rail ("Anime Spotlight"), the Anime genre filter, anime search and anime
  detail all resolve through TMDB: `with_genres=16` (Animation) plus normal TMDB
  search/detail routes.
- Identity stays the provider-neutral `MediaId` (`tmdb:<id>:tv`), so no
  downstream code changed shape.
- `AniListMapper` is retained but unused at runtime — kept because the Worker
  route and DTO contract remain in place for a future re-test, and because
  deleting it would lose the verified schema work.
- Recorded as a deviation from the brief (`TMDB + AniList`) with the cause
  documented rather than papered over.

## If AniList must be the source later

1. Re-test: their block may be temporary.
2. Or proxy through a non-Cloudflare host (Cloudflare does not offer residential
   egress; a paid egress proxy would be required).
3. Or use Kitsu, which is reachable today, at the cost of a second mapper.

None of these are silent switches: each changes what the app talks to and
therefore belongs in `NETWORK_ENDPOINTS.md` first.
