import { describe, it, expect } from "vitest";
import {
  PROVIDERS,
  enabledProviders,
  parseAllowlist,
  toPublic,
} from "../src/providers";

describe("provider registry", () => {
  it("never enables anything without an allowlist", () => {
    expect(enabledProviders(undefined)).toEqual([]);
    expect(enabledProviders("")).toEqual([]);
    expect(enabledProviders("   ")).toEqual([]);
  });

  it("enables only names that are allowlisted AND known", () => {
    const got = enabledProviders("vidsrc,vidnest,not-a-real-provider");
    expect(got.map((p) => p.id)).toEqual(["vidsrc", "vidnest"]);
  });

  it("is case and whitespace tolerant", () => {
    expect(parseAllowlist(" VidSrc , VIDFAST ")).toEqual(new Set(["vidsrc", "vidfast"]));
  });

  it("does not invent providers", () => {
    expect(enabledProviders("evil.example")).toEqual([]);
  });

  it("registers the ten providers Streambert ships", () => {
    const ids = PROVIDERS.map((p) => p.id).sort();
    expect(ids).toEqual(
      [
        "aether",
        "devideosrc",
        "frembed",
        "hianime",
        "kinohub",
        "vidfast",
        "vidlove",
        "vidnest",
        "vidrift",
        "vidsrc",
      ].sort(),
    );
  });

  it("every provider is https, authorised-by-operator and fully specified", () => {
    for (const p of PROVIDERS) {
      expect(p.requiresOperatorAuthorisation).toBe(true);
      expect(p.hosts.length).toBeGreaterThan(0);
      expect(p.supportsMovies || p.supportsTv || p.supportsAnime).toBe(true);
      for (const t of [p.movieUrlTemplate, p.tvUrlTemplate, p.animeUrlTemplate]) {
        if (t && t.includes("://")) expect(t.startsWith("https://")).toBe(true);
      }
      // A dedicated anime route must actually exist if it is advertised.
      if (p.dedicatedAnimeRoute && p.supportsAnime) {
        expect(p.animeUrlTemplate ?? p.movieUrlTemplate).toBeTruthy();
      }
    }
  });

  it("anime-only providers do not claim movies or TV", () => {
    const hianime = PROVIDERS.find((p) => p.id === "hianime")!;
    expect(hianime.supportsMovies).toBe(false);
    expect(hianime.supportsTv).toBe(false);
    expect(hianime.supportsAnime).toBe(true);
  });

  it("public shape exposes allowlist + templates but nothing operator-only", () => {
    const pub = toPublic(PROVIDERS[0]!) as unknown as Record<string, unknown>;
    expect(pub.authorised).toBe(true);
    expect(Array.isArray(pub.hosts)).toBe(true);
    expect("requiresOperatorAuthorisation" in pub).toBe(false);
  });
});
