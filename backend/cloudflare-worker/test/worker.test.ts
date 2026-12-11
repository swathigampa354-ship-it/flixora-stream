import { describe, expect, it, beforeEach, vi } from "vitest";
import worker, { normaliseWyzie, __resetRateLimitForTests, type Env } from "../src/index";

/* ---------------------------------------------------------------- helpers */

/** Minimal Cache API stub so handlers can run outside workerd. */
const cacheStore = new Map<string, Response>();
const cachesStub = {
  default: {
    async match(req: Request) {
      const hit = cacheStore.get(req.url);
      return hit ? hit.clone() : undefined;
    },
    async put(req: Request, res: Response) {
      cacheStore.set(req.url, res.clone());
    },
  },
};
(globalThis as any).caches = cachesStub;

const ctx = {
  waitUntil: (p: Promise<unknown>) => p,
  passThroughOnException: () => {},
} as unknown as ExecutionContext;

const baseEnv: Env = {
  TMDB_ACCESS_TOKEN: "test-token",
  WYZIE_API_KEY: "test-key",
  TMDB_BASE: "https://api.themoviedb.org/3",
  WYZIE_BASE: "https://sub.wyzie.io",
  ANILIST_API_URL: "https://graphql.anilist.co",
  CACHE_TTL_SECONDS: "1800",
};

function call(path: string, env: Env = baseEnv, init: RequestInit = {}) {
  return worker.fetch(new Request(`https://api.test${path}`, init), env, ctx);
}

function mockFetch(body: unknown, status = 200) {
  const calls: { url: string; init?: RequestInit }[] = [];
  const fn = vi.fn(async (url: any, init?: RequestInit) => {
    calls.push({ url: String(url), init });
    return new Response(JSON.stringify(body), {
      status,
      headers: { "content-type": "application/json" },
    });
  });
  (globalThis as any).fetch = fn;
  return calls;
}

beforeEach(() => {
  __resetRateLimitForTests();
  cacheStore.clear();
});

/* ------------------------------------------------------------------ tests */

describe("routing and error contract", () => {
  it("answers /health", async () => {
    const res = await call("/health");
    expect(res.status).toBe(200);
    const body = (await res.json()) as any;
    expect(body.status).toBe("ok");
  });

  it("returns a structured 404 for unknown routes", async () => {
    const res = await call("/nope");
    expect(res.status).toBe(404);
    const body: any = await res.json();
    expect(body.error.code).toBe("not_found");
  });

  it("rejects non-GET with 405", async () => {
    const res = await call("/health", baseEnv, { method: "POST" });
    expect(res.status).toBe(405);
  });

  it("never exposes the TMDB token in responses", async () => {
    mockFetch({ page: 1, results: [] });
    const res = await call("/v1/movies/popular");
    const text = await res.text();
    expect(text).not.toContain("test-token");
  });

  it("sends the TMDB token only to the upstream", async () => {
    const calls = mockFetch({ results: [] });
    await call("/v1/movies/popular");
    expect(calls[0]!.url).toContain("api.themoviedb.org");
    expect((calls[0]!.init!.headers as Record<string, string>).authorization).toBe("Bearer test-token");
  });
});

describe("TMDB proxy", () => {
  it("maps trending to /trending/movie/week", async () => {
    const calls = mockFetch({ results: [] });
    await call("/v1/movies/trending");
    expect(calls[0]!.url).toContain("/trending/movie/week");
  });

  it("maps on_the_air for tv", async () => {
    const calls = mockFetch({ results: [] });
    await call("/v1/tv/on_the_air");
    expect(calls[0]!.url).toContain("/tv/on_the_air");
  });

  it("rejects an unknown list name", async () => {
    const res = await call("/v1/movies/whatever");
    expect(res.status).toBe(404);
  });

  it("validates page numbers", async () => {
    const res = await call("/v1/movies/popular?page=abc");
    expect(res.status).toBe(400);
  });

  it("validates region codes", async () => {
    const res = await call("/v1/movies/popular?region=india");
    expect(res.status).toBe(400);
  });

  it("attaches append_to_response for movie details", async () => {
    const calls = mockFetch({ id: 603 });
    await call("/v1/movies/603");
    expect(calls[0]!.url).toContain("append_to_response=");
    expect(calls[0]!.url).toContain("credits");
  });

  it("builds season URLs", async () => {
    const calls = mockFetch({ episodes: [] });
    await call("/v1/tv/1399/season/1");
    expect(calls[0]!.url).toContain("/tv/1399/season/1");
  });

  it("rejects a non numeric season", async () => {
    const res = await call("/v1/tv/1399/season/abc");
    expect(res.status).toBe(404); // pattern does not match at all
  });

  it("issues a cached second request", async () => {
    const calls = mockFetch({ results: [1] });
    const a = await call("/v1/movies/popular");
    const b = await call("/v1/movies/popular");
    expect(calls).toHaveLength(1);
    expect(b.headers.get("x-cache")).toBe("HIT");
    expect(await a.json()).toEqual({ results: [1] });
  });

  it("surfaces upstream 401 as upstream_auth", async () => {
    mockFetch({}, 401);
    const res = await call("/v1/movies/popular");
    expect(res.status).toBe(502);
    expect((await res.json() as any).error.code).toBe("upstream_auth");
  });

  it("surfaces 404 as not_found without echoing the body", async () => {
    mockFetch({ status_message: "secret upstream detail" }, 404);
    const res = await call("/v1/movies/999999999");
    expect(res.status).toBe(404);
    expect(await res.text()).not.toContain("secret upstream detail");
  });

  it("returns 503 when the token is missing", async () => {
    const res = await call("/v1/movies/popular", { ...baseEnv, TMDB_ACCESS_TOKEN: "" });
    expect(res.status).toBe(503);
  });

  it("reports a timeout as 504", async () => {
    (globalThis as any).fetch = vi.fn(() => Promise.reject(new Error("The operation was aborted")));
    const res = await call("/v1/movies/popular");
    expect(res.status).toBe(504);
  });

  it("validates discover sort_by against an allow list", async () => {
    const bad = await call("/v1/discover?type=movie&sort_by=DROP%20TABLE");
    expect(bad.status).toBe(400);
    mockFetch({ results: [] });
    const ok = await call("/v1/discover?type=movie&sort_by=popularity.desc&with_genres=28,12");
    expect(ok.status).toBe(200);
  });

  it("validates search query length", async () => {
    expect((await call("/v1/search?q=")).status).toBe(400);
    expect((await call(`/v1/search?q=${"a".repeat(101)}`)).status).toBe(400);
    mockFetch({ results: [] });
    expect((await call("/v1/search?q=dune")).status).toBe(200);
  });
});

describe("AniList proxy", () => {
  it("posts a GraphQL query and passes through the body", async () => {
    const calls = mockFetch({ data: { Page: { media: [] } } });
    const res = await call("/v1/anime/trending");
    expect(res.status).toBe(200);
    expect(calls[0]!.url).toBe("https://graphql.anilist.co");
    const body = JSON.parse(String(calls[0]!.init!.body));
    expect(body.variables.sort).toEqual(["TRENDING_DESC"]);
    expect(body.variables.type).toBe("ANIME");
  });

  it("maps airing to RELEASING status", async () => {
    const calls = mockFetch({ data: {} });
    await call("/v1/anime/airing");
    const body = JSON.parse(String(calls[0]!.init!.body));
    expect(body.variables.status).toBe("RELEASING");
  });

  it("rejects a bad anime id", async () => {
    expect((await call("/v1/anime/abc")).status).toBe(404);
  });

  it("maps AniList 429 to rate_limited", async () => {
    mockFetch({}, 429);
    const res = await call("/v1/anime/popular");
    expect(res.status).toBe(429);
  });
});

describe("subtitles", () => {
  it("normalises the real Wyzie payload shape", () => {
    // Shape captured from the live API on 2026-12-11.
    const out = normaliseWyzie(
      [
        {
          id: "45899",
          url: "https://sub.wyzie.io/c/abc/id/1?format=srt&lang=en",
          format: "srt",
          encoding: "UTF-8",
          display: "English",
          language: "en",
          media: '"Game of Thrones" Winter Is Coming',
          isHearingImpaired: true,
          source: "charlie",
          release: "Game.of.Thrones.S01E01.1080p",
          downloadCount: 900,
          ai: false,
        },
        {
          id: "2",
          url: "/c/def/id/2.srt",
          format: "ASS",
          display: "German",
          language: "de",
          ai: true,
          downloadCount: 0,
        },
        { id: "3" },
      ],
      "https://sub.wyzie.io",
    );
    expect(out).toHaveLength(2);
    // relative url resolved and format lower-cased
    expect(out[1]!.url).toBe("https://sub.wyzie.io/c/def/id/2.srt");
    expect(out[1]!.format).toBe("ass");
    expect(out[1]!.aiTranslated).toBe(true);
    // ranking: non-AI first even though the AI entry has a lower index
    expect(out[0]!.language).toBe("en");
    expect(out[0]!.hearingImpaired).toBe(true);
    expect(out[0]!.release).toContain("Game.of.Thrones");
    expect(out[0]!.source).toBe("charlie");
    expect(out[0]!.downloadCount).toBe(900);
    expect(out[0]!.encoding).toBe("UTF-8");
    // entries without a url are dropped, not rendered
    expect(out.find((s) => s.id === "3")).toBeUndefined();
  });

  it("validates the tmdb id and type", async () => {
    expect((await call("/v1/subtitles?id=abc")).status).toBe(400);
    expect((await call("/v1/subtitles?id=603&type=xx")).status).toBe(400);
  });

  it("sends the key upstream but never back to the client", async () => {
    const calls = mockFetch([{ url: "/a.srt", language: "en" }]);
    const res = await call("/v1/subtitles?id=603&type=movie&language=en");
    const text = await res.text();
    expect(text).not.toContain("test-key");
    expect(calls[0]!.url).toContain("key=test-key");
    expect(JSON.parse(text).results).toHaveLength(1);
  });

  it("degrades to an empty list when Wyzie fails (never blocks playback)", async () => {
    (globalThis as any).fetch = vi.fn(async () => new Response("boom", { status: 500 }));
    const res = await call("/v1/subtitles?id=603&type=tv&season=1&episode=2");
    expect(res.status).toBe(200);
    const body = await res.json() as any;
    expect(body.results).toEqual([]);
    expect(body.degraded).toBe(true);
  });

  it("degrades when no key is configured", async () => {
    const res = await call("/v1/subtitles?id=603", { ...baseEnv, WYZIE_API_KEY: "" });
    expect((await res.json() as any).degraded).toBe(true);
  });
});

describe("config and providers", () => {
  it("reports which secrets are configured", async () => {
    const body: any = await (await call("/v1/config")).json();
    expect(body.tmdbConfigured).toBe(true);
    expect(body.wyzieConfigured).toBe(true);
    expect(body.features.downloads).toBe(false);
  });

  it("ships no providers by default", async () => {
    const body: any = await (await call("/v1/providers")).json();
    expect(body.providers).toEqual([]);
  });
});

describe("rate limiting and CORS", () => {
  it("applies CORS headers to responses", async () => {
    const res = await call("/health");
    expect(res.headers.get("access-control-allow-origin")).toBe("*");
  });

  it("answers preflight with 204", async () => {
    const res = await call("/health", baseEnv, { method: "OPTIONS" });
    expect(res.status).toBe(204);
  });

  it("limits a single IP to the configured burst", async () => {
    let last: Response | undefined;
    for (let i = 0; i < 125; i++) last = await call("/health");
    expect(last!.status).toBe(429);
    expect(last!.headers.get("retry-after")).toBeTruthy();
  });
});
