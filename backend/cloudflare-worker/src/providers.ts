/**
 * Provider registry — the native Kotlin equivalent of Streambert's
 * `PLAYER_SOURCES` table (src/utils/api.js in truelockmc/streambert, GPL-3.0).
 *
 * HOW THIS DIFFERS FROM STREAMBERT, DELIBERATELY
 * ----------------------------------------------
 * Streambert embeds this table in the client. Flixora serves it from the Worker
 * instead, for three practical reasons:
 *
 *  1. These hosts move constantly (three of the ten had already changed or died
 *     by the time this was written). A host change must not require an app
 *     release.
 *  2. The WebView allowlist is security-relevant. Keeping it server-side means a
 *     compromised client build cannot widen it.
 *  3. Localisation / regional routing can later be decided per request.
 *
 * WHAT THIS IS NOT
 * ----------------
 * This is a *transport* registry: it describes where an embed page lives and
 * what identifiers it wants. It makes no claim that any host is licensed to
 * distribute any title. Every provider here is marked
 * `requiresOperatorAuthorisation: true`, and `/v1/providers` only returns
 * providers that an operator has explicitly enabled via the
 * `PROVIDER_ALLOWLIST` Worker variable. With no allowlist set the endpoint
 * returns an empty list and the app says "no authorised source" — which is the
 * default state of this deployment.
 *
 * Replaceable/removable at any time without touching the APK.
 */

export type ProviderIdType = "tmdb" | "imdb" | "anilist" | "kinopoisk";

export type ProviderMode = "embed" | "hls" | "dash" | "mp4";

export interface ProviderDefinition {
  id: string;
  label: string;
  /** false => never returned, even if allowlisted. Kept for audit trail. */
  requiresOperatorAuthorisation: true;
  /** Hosts (and their subdomains) the embedded WebView may navigate to. */
  hosts: string[];
  supportsMovies: boolean;
  supportsTv: boolean;
  supportsAnime: boolean;
  idType: ProviderIdType;
  /** True when the page exposes a <video> element we can drive and poll. */
  supportsProgress: boolean;
  /**
   * True when the player sits inside a nested iframe. The Kotlin side then
   * relies on the page's own controls rather than faking an overlay it cannot
   * actually drive.
   */
  nestedFrames: boolean;
  /** True when anime needs a dedicated route rather than the movie/tv one. */
  dedicatedAnimeRoute: boolean;
  /** Region hint, purely informational in the UI. */
  note?: string;
  /** Template with {id} {season} {episode} {lang}. */
  movieUrlTemplate?: string;
  tvUrlTemplate?: string;
  animeUrlTemplate?: string;
  mode: ProviderMode;
}

/**
 * The registry, transcribed from Streambert's PLAYER_SOURCES and then checked
 * against the live hosts on 2026-12-12 (see docs/PROVIDER_COMPATIBILITY.md).
 *
 * `hosts` lists every domain the player page may pull from; the element that
 * decides whether a page can be framed at all is the WebView allowlist, so it
 * has to include the player CDN hosts, not just the landing host.
 */
export const PROVIDERS: ProviderDefinition[] = [
  {
    id: "vidsrc",
    label: "VidSrc",
    requiresOperatorAuthorisation: true,
    hosts: ["vsembed.su", "vidsrc.to", "vidsrc.xyz", "cloudnestra.com", "workers.dev"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: true,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: true,
    dedicatedAnimeRoute: false,
    movieUrlTemplate: "https://vsembed.su/embed/movie/{id}",
    tvUrlTemplate: "https://vsembed.su/embed/tv/{id}/{season}/{episode}",
    mode: "embed",
  },
  {
    id: "vidfast",
    label: "Vidfast",
    requiresOperatorAuthorisation: true,
    hosts: ["vidfast.vc", "vidfast.pro", "vidfast.in", "vidfast.io"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: true,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: false,
    dedicatedAnimeRoute: false,
    note: "Autoplay + theme parameters",
    movieUrlTemplate: "https://vidfast.vc/movie/{id}?autoPlay=true&theme=e50914",
    tvUrlTemplate: "https://vidfast.vc/tv/{id}/{season}/{episode}?autoPlay=true&theme=e50914",
    mode: "embed",
  },
  {
    id: "vidlove",
    label: "Vidlove",
    requiresOperatorAuthorisation: true,
    hosts: ["player.vidlove.cc", "vidlove.cc"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: false,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: false,
    dedicatedAnimeRoute: false,
    note: "Host unreachable at last check",
    movieUrlTemplate: "https://player.vidlove.cc/embed/movie/{id}",
    tvUrlTemplate: "https://player.vidlove.cc/embed/tv/{id}/{season}/{episode}",
    mode: "embed",
  },
  {
    id: "aether",
    label: "Aether",
    requiresOperatorAuthorisation: true,
    hosts: ["aether.ist"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: true,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: false,
    dedicatedAnimeRoute: false,
    note: "Multi-language audio",
    movieUrlTemplate: "https://aether.ist/media/tmdb-movie-{id}",
    tvUrlTemplate: "https://aether.ist/media/tmdb-tv-{id}/{season}/{episode}",
    mode: "embed",
  },
  {
    id: "vidrift",
    label: "Vidrift",
    requiresOperatorAuthorisation: true,
    hosts: ["embed.vidrift.net", "vidrift.net"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: true,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: false,
    dedicatedAnimeRoute: false,
    note: "Streambert's default non-anime source",
    movieUrlTemplate: "https://embed.vidrift.net/embed/movie/{id}?title=true",
    tvUrlTemplate: "https://embed.vidrift.net/embed/tv/{id}/{season}/{episode}?title=true",
    mode: "embed",
  },
  {
    id: "vidnest",
    label: "Vidnest",
    requiresOperatorAuthorisation: true,
    hosts: ["vidnest.fun"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: true,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: false,
    dedicatedAnimeRoute: true,
    note: "Dedicated anime route (AniList id)",
    movieUrlTemplate: "https://vidnest.fun/movie/{id}",
    tvUrlTemplate: "https://vidnest.fun/tv/{id}/{season}/{episode}",
    animeUrlTemplate: "https://vidnest.fun/anime/{anilist}/{episode}/{lang}",
    mode: "embed",
  },
  {
    id: "devideosrc",
    label: "DeVideoSrc",
    requiresOperatorAuthorisation: true,
    hosts: ["devideosrc.co"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: false,
    idType: "imdb",
    supportsProgress: true,
    nestedFrames: true,
    dedicatedAnimeRoute: false,
    note: "German; needs an IMDb id",
    movieUrlTemplate: "https://devideosrc.co/custom/movie/{id}",
    tvUrlTemplate: "https://devideosrc.co/custom/serial/{id}/{season}/{episode}",
    mode: "embed",
  },
  {
    id: "frembed",
    label: "Frembed",
    requiresOperatorAuthorisation: true,
    hosts: ["frembed.uno", "frembed.bar"],
    supportsMovies: true,
    supportsTv: true,
    supportsAnime: false,
    idType: "tmdb",
    supportsProgress: true,
    nestedFrames: true,
    dedicatedAnimeRoute: false,
    note: "French",
    movieUrlTemplate: "https://frembed.uno/embed/movie/{id}",
    tvUrlTemplate: "https://frembed.uno/embed/serie/{id}?sa={season}&epi={episode}",
    mode: "embed",
  },
  {
    id: "kinohub",
    label: "KinoHub",
    requiresOperatorAuthorisation: true,
    hosts: ["on.kinohub.vip", "kinohub.vip"],
    supportsMovies: true,
    supportsTv: false,
    supportsAnime: false,
    idType: "kinopoisk",
    supportsProgress: true,
    nestedFrames: true,
    dedicatedAnimeRoute: false,
    note: "Russian; movie-only; host unreachable at last check",
    movieUrlTemplate: "https://on.kinohub.vip/movie/{id}",
    mode: "embed",
  },
  {
    id: "hianime",
    label: "HiAnime",
    requiresOperatorAuthorisation: true,
    hosts: ["hianime.at", "hianime.to", "hianime.nz"],
    supportsMovies: false,
    supportsTv: false,
    supportsAnime: true,
    idType: "anilist",
    supportsProgress: false,
    nestedFrames: true,
    dedicatedAnimeRoute: true,
    note: "Anime only; Streambert's default anime source; page has no drivable <video>",
    movieUrlTemplate: "https://hianime.at",
    tvUrlTemplate: "https://hianime.at",
    mode: "embed",
  },
];

/** Parses `PROVIDER_ALLOWLIST="vidsrc,vidfast,vidnest"` into a set. */
export function parseAllowlist(raw: string | undefined): Set<string> {
  if (!raw) return new Set();
  return new Set(
    raw
      .split(",")
      .map((s) => s.trim().toLowerCase())
      .filter((s) => s.length > 0),
  );
}

/**
 * Providers the operator has actually enabled.
 *
 * Nothing is returned unless it appears in the allowlist AND exists in the
 * registry. Unknown names in the allowlist are ignored, never fabricated.
 */
export function enabledProviders(allowlistRaw: string | undefined): ProviderDefinition[] {
  const allow = parseAllowlist(allowlistRaw);
  if (allow.size === 0) return [];
  return PROVIDERS.filter((p) => allow.has(p.id.toLowerCase()));
}

/** Public shape returned by `/v1/providers` — no operator-only fields leak. */
export interface PublicProvider {
  id: string;
  label: string;
  authorised: true;
  hosts: string[];
  supportsMovies: boolean;
  supportsTv: boolean;
  supportsAnime: boolean;
  idType: ProviderIdType;
  supportsProgress: boolean;
  nestedFrames: boolean;
  dedicatedAnimeRoute: boolean;
  note?: string;
  mode: ProviderMode;
  movieUrlTemplate?: string;
  tvUrlTemplate?: string;
  animeUrlTemplate?: string;
}

export function toPublic(p: ProviderDefinition): PublicProvider {
  return {
    id: p.id,
    label: p.label,
    authorised: true,
    hosts: p.hosts,
    supportsMovies: p.supportsMovies,
    supportsTv: p.supportsTv,
    supportsAnime: p.supportsAnime,
    idType: p.idType,
    supportsProgress: p.supportsProgress,
    nestedFrames: p.nestedFrames,
    dedicatedAnimeRoute: p.dedicatedAnimeRoute,
    note: p.note,
    mode: p.mode,
    movieUrlTemplate: p.movieUrlTemplate,
    tvUrlTemplate: p.tvUrlTemplate,
    animeUrlTemplate: p.animeUrlTemplate,
  };
}
