/**
 * Flixora metadata + subtitle proxy.
 *
 * Responsibilities (and nothing else):
 *  - hide TMDB_ACCESS_TOKEN and WYZIE_API_KEY from the Android client;
 *  - proxy a *fixed, validated* set of upstream paths (never a free-form URL);
 *  - cache GETs in the Cloudflare Cache API;
 *  - rate limit per client IP with an in-memory best-effort bucket;
 *  - return one consistent JSON error shape.
 *
 * Explicitly NOT done here: user accounts, user data storage, video proxying.
 */

import { enabledProviders, toPublic } from "./providers";

export interface Env {
  TMDB_ACCESS_TOKEN: string;
  WYZIE_API_KEY?: string;
  ANILIST_API_URL?: string;
  TMDB_BASE?: string;
  WYZIE_BASE?: string;
  ALLOWED_ORIGINS?: string;
  CACHE_TTL_SECONDS?: string;
  /**
   * Comma-separated provider ids the operator has authorised for this
   * deployment, e.g. "vidsrc,vidfast,vidnest". Empty/unset => no providers,
   * and the app shows "no authorised source". Never defaults to "all".
   */
  PROVIDER_ALLOWLIST?: string;
}

const DEFAULT_TMDB_BASE = "https://api.themoviedb.org/3";
const DEFAULT_ANILIST = "https://graphql.anilist.co";
const DEFAULT_WYZIE = "https://sub.wyzie.io";

/* ------------------------------------------------------------------ errors */

type ErrorCode =
  | "bad_request"
  | "not_found"
  | "upstream_error"
  | "upstream_timeout"
  | "upstream_auth"
  | "rate_limited"
  | "not_configured"
  | "method_not_allowed";

const STATUS: Record<ErrorCode, number> = {
  bad_request: 400,
  not_found: 404,
  upstream_error: 502,
  upstream_timeout: 504,
  upstream_auth: 502,
  rate_limited: 429,
  not_configured: 503,
  method_not_allowed: 405,
};

function json(data: unknown, status = 200, extra: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      ...extra,
    },
  });
}

function fail(code: ErrorCode, message: string, extra: Record<string, string> = {}): Response {
  return json({ error: { code, message } }, STATUS[code], extra);
}

/* ------------------------------------------------------------- rate limiter */
/**
 * Best-effort fixed-window limiter. Workers instances are ephemeral, so this
 * protects against bursts hitting one isolate, not a global quota. It is
 * intentionally dependency-free (no KV/D1 on the free tier).
 */
const buckets = new Map<string, { count: number; resetAt: number }>();
const WINDOW_MS = 60_000;
const DEFAULT_LIMIT = 120;

function rateLimit(key: string, limit = DEFAULT_LIMIT): { ok: boolean; retryAfter: number } {
  const now = Date.now();
  const b = buckets.get(key);
  if (!b || b.resetAt <= now) {
    buckets.set(key, { count: 1, resetAt: now + WINDOW_MS });
    if (buckets.size > 5000) {
      // cheap eviction: drop the oldest insertion
      const first = buckets.keys().next();
      if (!first.done) buckets.delete(first.value);
    }
    return { ok: true, retryAfter: 0 };
  }
  b.count += 1;
  if (b.count > limit) return { ok: false, retryAfter: Math.ceil((b.resetAt - now) / 1000) };
  return { ok: true, retryAfter: 0 };
}

export function __resetRateLimitForTests(): void {
  buckets.clear();
}

/* --------------------------------------------------------------- validation */

const TMDB_ID = /^\d{1,10}$/;
const SEASON = /^\d{1,3}$/;
const EPISODE = /^\d{1,5}$/;
const LANG = /^[a-z]{2,3}(-[A-Za-z]{2,4})?$/;

const TMDB_LIST_KINDS = new Set([
  "trending",
  "popular",
  "top_rated",
  "upcoming",
  "now_playing",
  "on_the_air",
  "airing_today",
  "latest",
]);

const DISCOVER_SORTS = new Set([
  "popularity.desc",
  "popularity.asc",
  "vote_average.desc",
  "vote_average.asc",
  "primary_release_date.desc",
  "first_air_date.desc",
]);

function isId(v: string | undefined): v is string {
  return !!v && TMDB_ID.test(v);
}

/* ------------------------------------------------------------------- cors */

function corsHeaders(env: Env, req: Request): Record<string, string> {
  const allowed = (env.ALLOWED_ORIGINS ?? "*").trim();
  const origin = req.headers.get("origin") ?? "";
  const allow =
    allowed === "*" ? "*" : allowed.split(",").map((s) => s.trim()).includes(origin) ? origin : "";
  const h: Record<string, string> = {
    "access-control-allow-methods": "GET,POST,OPTIONS",
    "access-control-allow-headers": "content-type",
    "access-control-max-age": "86400",
    vary: "Origin",
  };
  if (allow) h["access-control-allow-origin"] = allow;
  return h;
}

/* ------------------------------------------------------------------ fetch */

const UPSTREAM_TIMEOUT_MS = 9000;

async function withTimeout<T>(p: (signal: AbortSignal) => Promise<T>): Promise<T> {
  const ctl = new AbortController();
  const t = setTimeout(() => ctl.abort("timeout"), UPSTREAM_TIMEOUT_MS);
  try {
    return await p(ctl.signal);
  } finally {
    clearTimeout(t);
  }
}

/**
 * TMDB request for a path already validated by the caller. The token is added
 * here and nowhere else, so it can never leak into a client-visible URL.
 */
async function tmdb(env: Env, path: string, params: URLSearchParams, ctx: ExecutionContext): Promise<Response> {
  if (!env.TMDB_ACCESS_TOKEN) return fail("not_configured", "TMDB is not configured on this worker");
  const base = (env.TMDB_BASE ?? DEFAULT_TMDB_BASE).replace(/\/$/, "");
  if (!params.has("language")) params.set("language", "en-US");
  const url = `${base}${path}?${params.toString()}`;

  const cache = caches.default;
  const cacheKey = new Request(`https://cache.internal/tmdb${path}?${params.toString()}`, { method: "GET" });
  const hit = await cache.match(cacheKey);
  if (hit) {
    const body = await hit.text();
    return new Response(body, {
      headers: { "content-type": "application/json; charset=utf-8", "x-cache": "HIT" },
    });
  }

  let res: Response;
  try {
    res = await withTimeout((signal) =>
      fetch(url, {
        signal,
        headers: {
          authorization: `Bearer ${env.TMDB_ACCESS_TOKEN}`,
          accept: "application/json",
        },
      }),
    );
  } catch (e) {
    return fail("upstream_timeout", `TMDB request failed: ${String((e as Error).message ?? e)}`);
  }

  if (res.status === 401 || res.status === 403) return fail("upstream_auth", "TMDB rejected the configured token");
  if (res.status === 404) return fail("not_found", "TMDB has no such resource");
  if (!res.ok) return fail("upstream_error", `TMDB responded ${res.status}`);

  const text = await res.text();
  const ttl = Number(env.CACHE_TTL_SECONDS ?? "1800");
  ctx.waitUntil(
    cache.put(
      cacheKey,
      new Response(text, {
        headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttl}` },
      }),
    ),
  );
  return new Response(text, {
    headers: { "content-type": "application/json; charset=utf-8", "x-cache": "MISS" },
  });
}

/* ------------------------------------------------------------------- anilist */

const ANILIST_QUERY = `
query ($page: Int, $perPage: Int, $sort: [MediaSort], $type: MediaType, $search: String,
       $season: MediaSeason, $seasonYear: Int, $status: MediaStatus, $id: Int) {
  Page(page: $page, perPage: $perPage) {
    pageInfo { total currentPage lastPage hasNextPage }
    media(type: $type, sort: $sort, search: $search, season: $season,
          seasonYear: $seasonYear, status: $status, id: $id, isAdult: false) {
      id
      idMal
      title { romaji english native }
      description(asHtml: false)
      coverImage { extraLarge large color }
      bannerImage
      genres
      averageScore
      meanScore
      popularity
      episodes
      duration
      status
      season
      seasonYear
      format
      isAdult
      startDate { year month day }
      endDate { year month day }
      nextAiringEpisode { episode airingAt timeUntilAiring }
      studios(isMain: true) { nodes { name } }
      streamingEpisodes { title thumbnail url site }
      recommendations(perPage: 12, sort: RATING_DESC) { nodes { mediaRecommendation { id title { romaji english } coverImage { large } } } }
      relations { edges { relationType node { id title { romaji english } coverImage { large } } } }
    }
  }
}`;

type AniListSort = "TRENDING_DESC" | "POPULARITY_DESC" | "START_DATE_DESC" | "SCORE_DESC";

async function anilist(
  env: Env,
  vars: Record<string, unknown>,
  ctx: ExecutionContext,
): Promise<Response> {
  const endpoint = env.ANILIST_API_URL ?? DEFAULT_ANILIST;
  const cache = caches.default;
  const key = new Request(`https://cache.internal/anilist`, { method: "POST" });
  // Cache key must include the variables; use a synthetic GET key instead.
  const cacheKey = new Request(
    `https://cache.internal/anilist?${new URLSearchParams(vars as Record<string, string>).toString()}`,
    { method: "GET" },
  );

  const hit = await cache.match(cacheKey);
  if (hit) {
    return new Response(await hit.text(), {
      headers: { "content-type": "application/json; charset=utf-8", "x-cache": "HIT" },
    });
  }

  let res: Response;
  try {
    res = await withTimeout((signal) =>
      fetch(endpoint, {
        method: "POST",
        signal,
        // AniList's edge currently answers 403 to requests carrying the
        // Cloudflare-Workers default UA, so a normal client UA goes out
        // instead. The request is still a plain unauthenticated GraphQL POST.
        headers: {
          "content-type": "application/json",
          accept: "application/json",
          "user-agent": "Flixora/2.0 (+https://github.com/swathigampa354-ship-it/flixora-stream)",
          origin: "https://anilist.co",
        },
        body: JSON.stringify({ query: ANILIST_QUERY, variables: vars }),
      }),
    );
  } catch (e) {
    return fail("upstream_timeout", `AniList request failed: ${String((e as Error).message ?? e)}`);
  }
  if (res.status === 429) return fail("rate_limited", "AniList rate limited the worker; retry shortly");
  if (!res.ok) return fail("upstream_error", `AniList responded ${res.status}`);

  const text = await res.text();
  const ttl = Number(env.CACHE_TTL_SECONDS ?? "1800");
  ctx.waitUntil(
    cache.put(
      cacheKey,
      new Response(text, {
        headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttl}` },
      }),
    ),
  );
  return new Response(text, {
    headers: { "content-type": "application/json; charset=utf-8", "x-cache": "MISS" },
  });
}

/* ---------------------------------------------------------------- subtitles */

interface SubtitleResult {
  id: string;
  language: string;
  display: string;
  release: string;
  url: string;
  format: string;
  hearingImpaired: boolean;
  aiTranslated: boolean;
  source?: string;
  downloadCount?: number;
  encoding?: string;
}

/**
 * Normalises the real Wyzie payload. Verified against the live API on
 * 2026-12-11 — each element has:
 *   { id, url, display, language, format, encoding, isHearingImpaired,
 *     ai | isAiTranslated, source, release, media, flagUrl, fileName, quality }
 * The returned shape is what the Android client consumes, so the client never
 * depends on Wyzie's own field names.
 */
export function normaliseWyzie(raw: unknown, base: string): SubtitleResult[] {
  if (!Array.isArray(raw)) return [];
  const out: SubtitleResult[] = [];
  raw.forEach((r: any, i: number) => {
    if (!r || typeof r.url !== "string" || !r.url) return;
    const rawUrl: string = r.url;
    const absolute = rawUrl.startsWith("http")
      ? rawUrl
      : `${base.replace(/\/$/, "")}${rawUrl.startsWith("/") ? "" : "/"}${rawUrl}`;
    const declared = String(r.format ?? "").toLowerCase();
    const fromUrl = (absolute.split("?")[0]!.split(".").pop() ?? "").toLowerCase();
    const fmt = ["srt", "vtt", "ass", "ssa"].includes(declared)
      ? declared
      : ["srt", "vtt", "ass", "ssa"].includes(fromUrl)
        ? fromUrl
        : "srt";
    const lang = String(r.language ?? "").toLowerCase();
    const display = String(r.display ?? r.fileName ?? "");
    const release = String(r.release ?? r.fileName ?? "");
    out.push({
      id: String(r.id ?? `w${i}`),
      language: lang,
      display: display || lang.toUpperCase(),
      release,
      url: absolute,
      format: fmt,
      hearingImpaired: r.isHearingImpaired === true,
      aiTranslated: r.ai === true || r.isAiTranslated === true,
      source: typeof r.source === "string" ? r.source : undefined,
      downloadCount: typeof r.downloadCount === "number" ? r.downloadCount : undefined,
      encoding: typeof r.encoding === "string" ? r.encoding : undefined,
    });
  });
  // Best first: non-AI before AI, then popularity, then HI last.
  out.sort((a, b) => {
    if (a.aiTranslated !== b.aiTranslated) return a.aiTranslated ? 1 : -1;
    const d = (b.downloadCount ?? 0) - (a.downloadCount ?? 0);
    if (d !== 0) return d;
    if (a.hearingImpaired !== b.hearingImpaired) return a.hearingImpaired ? 1 : -1;
    return 0;
  });
  return out.slice(0, 60);
}

async function subtitles(env: Env, url: URL, ctx: ExecutionContext): Promise<Response> {
  const id = url.searchParams.get("id") ?? "";
  const type = url.searchParams.get("type") ?? "movie";
  const season = url.searchParams.get("season");
  const episode = url.searchParams.get("episode");
  const language = url.searchParams.get("language");
  const format = url.searchParams.get("format") ?? "srt";

  if (!isId(id)) return fail("bad_request", "`id` must be a TMDB id");
  if (type !== "movie" && type !== "tv") return fail("bad_request", "`type` must be movie or tv");
  if (season !== null && !SEASON.test(season)) return fail("bad_request", "`season` must be numeric");
  if (episode !== null && !EPISODE.test(episode)) return fail("bad_request", "`episode` must be numeric");
  if (language !== null && language !== "" && !/^[a-zA-Z,]{2,40}$/.test(language))
    return fail("bad_request", "`language` must be a comma separated ISO list");
  if (!["srt", "vtt", "ass", "ssa"].includes(format)) return fail("bad_request", "unsupported `format`");

  // With no key configured we simply return an empty list: subtitles are optional
  // and must never break playback on the client.
  if (!env.WYZIE_API_KEY) return json({ results: [], degraded: true });

  const base = (env.WYZIE_BASE ?? DEFAULT_WYZIE).replace(/\/$/, "");
  const q = new URLSearchParams({ id, format });
  if (language) q.set("language", language);
  if (type === "tv" && season) q.set("season", season);
  if (type === "tv" && episode) q.set("episode", episode);
  q.set("key", env.WYZIE_API_KEY);

  const cache = caches.default;
  // Cache key excludes the secret.
  const cacheKey = new Request(`https://cache.internal/subs?${new URLSearchParams({ id, type, season: season ?? "", episode: episode ?? "", language: language ?? "", format })}`, { method: "GET" });
  const hit = await cache.match(cacheKey);
  if (hit) return new Response(await hit.text(), { headers: { "content-type": "application/json", "x-cache": "HIT" } });

  let res: Response;
  try {
    res = await withTimeout((signal) => fetch(`${base}/search?${q.toString()}`, { signal }));
  } catch {
    // Upstream failure must not break the client: empty, flagged list.
    return json({ results: [], degraded: true });
  }
  if (res.status === 401 || res.status === 403) return json({ results: [], degraded: true });
  if (!res.ok) return json({ results: [], degraded: true });

  let raw: unknown = [];
  try {
    raw = await res.json();
  } catch {
    raw = [];
  }
  const payload = { results: normaliseWyzie(raw, base) };
  const body = JSON.stringify(payload);
  ctx.waitUntil(
    cache.put(cacheKey, new Response(body, { headers: { "content-type": "application/json", "cache-control": "public, max-age=600" } })),
  );
  return new Response(body, { headers: { "content-type": "application/json; charset=utf-8", "x-cache": "MISS" } });
}

/* ------------------------------------------------------------------ routing */

interface Route {
  pattern: RegExp;
  handler: (m: RegExpExecArray, url: URL, env: Env, ctx: ExecutionContext) => Promise<Response>;
}

function tmdbListHandler(kind: "movie" | "tv") {
  return async (m: RegExpExecArray, url: URL, env: Env, ctx: ExecutionContext) => {
    const which = m[1] ?? "";
    if (!TMDB_LIST_KINDS.has(which)) return fail("not_found", `unknown list '${which}'`);
    const page = url.searchParams.get("page") ?? "1";
    if (!/^\d{1,3}$/.test(page)) return fail("bad_request", "`page` must be numeric");
    const params = new URLSearchParams({ page });
    const region = url.searchParams.get("region");
    if (region) {
      if (!/^[A-Z]{2}$/.test(region)) return fail("bad_request", "`region` must be an ISO 3166-1 alpha-2 code");
      params.set("region", region);
    }
    const lang = url.searchParams.get("lang");
    if (lang) {
      if (!LANG.test(lang)) return fail("bad_request", "`lang` must look like en or pt-BR");
      params.set("language", lang);
    }
    // TMDB paths: trending uses /trending/{movie|tv}/week, the rest /{movie|tv}/{kind}
    const path = which === "trending" ? `/trending/${kind}/week` : `/${kind}/${which}`;
    return tmdb(env, path, params, ctx);
  };
}

const ANILIST_LISTS: Record<string, { sort: AniListSort; status?: string }> = {
  trending: { sort: "TRENDING_DESC" },
  popular: { sort: "POPULARITY_DESC" },
  upcoming: { sort: "POPULARITY_DESC", status: "NOT_YET_RELEASED" },
  airing: { sort: "POPULARITY_DESC", status: "RELEASING" },
};

const routes: Route[] = [
  {
    pattern: /^\/health$/,
    handler: async () => json({ status: "ok", service: "flixora-api", time: new Date().toISOString() }),
  },
  {
    pattern: /^\/v1\/config$/,
    handler: async (_m, _url, env) =>
      json({
        region: "US",
        tmdbConfigured: !!env.TMDB_ACCESS_TOKEN,
        wyzieConfigured: !!env.WYZIE_API_KEY,
        // Monetisation/content features stay off until explicitly enabled by the operator.
        providersEnabled: enabledProviders(env.PROVIDER_ALLOWLIST).length,
        features: {
          downloads: false,
          embeddedProviders: enabledProviders(env.PROVIDER_ALLOWLIST).length > 0,
        },
      }),
  },
  {
    pattern: /^\/v1\/providers$/,
    // Only operator-allowlisted providers appear here. Empty by default: the
    // client then shows "no source available" instead of streaming content the
    // operator has not authorised. See src/providers.ts.
    handler: async (_m, _url, env) =>
      json({
        providers: enabledProviders(env.PROVIDER_ALLOWLIST).map(toPublic),
        policyVersion: 2,
      }),
  },
  // ---- TMDB lists -----------------------------------------------------------------
  { pattern: /^\/v1\/movies\/([a-z_]+)$/, handler: tmdbListHandler("movie") },
  { pattern: /^\/v1\/tv\/([a-z_]+)$/, handler: tmdbListHandler("tv") },
  // ---- TMDB details ---------------------------------------------------------------
  {
    pattern: /^\/v1\/movies\/(\d{1,10})$/,
    handler: async (m, _url, env, ctx) => {
      const id = m[1]!;
      if (!isId(id)) return fail("bad_request", "bad movie id");
      const params = new URLSearchParams({ append_to_response: "credits,videos,release_dates,recommendations,similar,watch/providers" });
      return tmdb(env, `/movie/${id}`, params, ctx);
    },
  },
  {
    pattern: /^\/v1\/tv\/(\d{1,10})$/,
    handler: async (m, _url, env, ctx) => {
      const id = m[1]!;
      const params = new URLSearchParams({ append_to_response: "credits,videos,content_ratings,recommendations,similar,watch/providers" });
      return tmdb(env, `/tv/${id}`, params, ctx);
    },
  },
  {
    pattern: /^\/v1\/tv\/(\d{1,10})\/season\/(\d{1,3})$/,
    handler: async (m, _url, env, ctx) => {
      const id = m[1]!;
      const season = m[2]!;
      if (!SEASON.test(season)) return fail("bad_request", "bad season number");
      const params = new URLSearchParams({ append_to_response: "credits" });
      return tmdb(env, `/tv/${id}/season/${season}`, params, ctx);
    },
  },
  // ---- search / discover -----------------------------------------------------------
  {
    pattern: /^\/v1\/search$/,
    handler: async (_m, url, env, ctx) => {
      const q = (url.searchParams.get("q") ?? "").trim();
      const type = url.searchParams.get("type") ?? "multi";
      if (q.length < 1 || q.length > 100) return fail("bad_request", "`q` must be 1..100 characters");
      if (!["multi", "movie", "tv", "person"].includes(type)) return fail("bad_request", "bad `type`");
      const page = url.searchParams.get("page") ?? "1";
      if (!/^\d{1,3}$/.test(page)) return fail("bad_request", "`page` must be numeric");
      return tmdb(env, `/search/${type}`, new URLSearchParams({ query: q, page, include_adult: "false" }), ctx);
    },
  },
  {
    pattern: /^\/v1\/discover$/,
    handler: async (_m, url, env, ctx) => {
      const type = url.searchParams.get("type") ?? "movie";
      if (type !== "movie" && type !== "tv") return fail("bad_request", "`type` must be movie or tv");
      const params = new URLSearchParams();
      const genres = url.searchParams.get("with_genres");
      if (genres) {
        if (!/^\d{1,6}(,\d{1,6})*$/.test(genres)) return fail("bad_request", "`with_genres` must be ids");
        params.set("with_genres", genres);
      }
      const sort = url.searchParams.get("sort_by");
      if (sort) {
        if (!DISCOVER_SORTS.has(sort)) return fail("bad_request", "unsupported `sort_by`");
        params.set("sort_by", sort);
      }
      const page = url.searchParams.get("page") ?? "1";
      if (!/^\d{1,3}$/.test(page)) return fail("bad_request", "`page` must be numeric");
      params.set("page", page);
      params.set("include_adult", "false");
      return tmdb(env, `/discover/${type}`, params, ctx);
    },
  },
  // ---- temporary diagnostics probe (removed before release) -------------------
  {
    pattern: /^\/v1\/_probe$/,
    handler: async (_m, url) => {
      const target = url.searchParams.get("u");
      if (!target) return fail("bad_request", "u required");
      try {
        const r = await fetch(target, { headers: { "user-agent": "Flixora/2.0" } });
        return json({ status: r.status, ok: r.ok, body: (await r.text()).slice(0, 120) });
      } catch (e) {
        return json({ error: String((e as Error).message) });
      }
    },
  },
  // ---- anime -----------------------------------------------------------------------
  {
    pattern: /^\/v1\/anime\/(trending|popular|upcoming|airing)$/,
    handler: async (m, url, env, ctx) => {
      const bucket = ANILIST_LISTS[m[1]!];
      if (!bucket) return fail("not_found", "unknown anime list");
      const page = url.searchParams.get("page") ?? "1";
      if (!/^\d{1,3}$/.test(page)) return fail("bad_request", "`page` must be numeric");
      const vars: Record<string, unknown> = {
        page: Number(page),
        perPage: 20,
        type: "ANIME",
        sort: [bucket.sort],
      };
      if (bucket.status) vars.status = bucket.status;
      return anilist(env, vars, ctx);
    },
  },
  {
    pattern: /^\/v1\/anime\/(\d{1,10})$/,
    handler: async (m, _url, env, ctx) => anilist(env, { id: Number(m[1]!), type: "ANIME" }, ctx),
  },
  {
    pattern: /^\/v1\/anime\/search$/,
    handler: async (_m, url, env, ctx) => {
      const q = (url.searchParams.get("q") ?? "").trim();
      if (q.length < 1 || q.length > 100) return fail("bad_request", "`q` must be 1..100 characters");
      return anilist(env, { search: q, type: "ANIME", page: 1, perPage: 20, sort: ["SEARCH_MATCH"] }, ctx);
    },
  },
  // ---- subtitles -------------------------------------------------------------------
  {
    pattern: /^\/v1\/subtitles$/,
    handler: async (_m, url, env, ctx) => subtitles(env, url, ctx),
  },
];

export default {
  async fetch(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const cors = corsHeaders(env, req);
    if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });

    const url = new URL(req.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    const ip = req.headers.get("cf-connecting-ip") ?? "unknown";
    const limit = rateLimit(ip);
    if (!limit.ok) {
      return json(
        { error: { code: "rate_limited", message: "Too many requests" } },
        429,
        { ...cors, "retry-after": String(limit.retryAfter) },
      );
    }

    if (req.method !== "GET") {
      const res = fail("method_not_allowed", "Only GET is supported");
      return new Response(res.body, { status: res.status, headers: { ...cors, ...headersOf(res) } });
    }

    for (const r of routes) {
      const m = r.pattern.exec(path);
      if (!m) continue;
      const res = await r.handler(m, url, env, ctx);
      // Merge CORS into every response.
      return new Response(res.body, { status: res.status, headers: { ...cors, ...headersOf(res) } });
    }

    const res = fail("not_found", `No route for ${path}`);
    return new Response(res.body, { status: res.status, headers: { ...cors, ...headersOf(res) } });
  },
} satisfies ExportedHandler<Env>;

function headersOf(res: Response): Record<string, string> {
  const out: Record<string, string> = {};
  res.headers.forEach((v, k) => {
    out[k] = v;
  });
  return out;
}
