import asyncio, json
from playwright.async_api import async_playwright

UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")

TARGETS = [
    ("vidsrc",   "https://vsembed.su/embed/movie/438631"),
    ("vidfast",  "https://vidfast.vc/movie/438631?autoPlay=true"),
    ("aether",   "https://aether.ist/media/tmdb-movie-438631"),
    ("vidrift",  "https://embed.vidrift.net/embed/movie/438631"),
    ("vidnest",  "https://vidnest.fun/movie/438631"),
]

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(args=["--no-sandbox", "--autoplay-policy=no-user-gesture-required"])
        for name, url in TARGETS:
            ctx = await b.new_context(user_agent=UA, viewport={"width": 412, "height": 915})
            pg = await ctx.new_page()
            title, vids, frames, body = "", [], [], ""
            try:
                await pg.goto(url, wait_until="domcontentloaded", timeout=45000)
                await pg.wait_for_timeout(10000)
                vids = await pg.evaluate("""() => Array.from(document.querySelectorAll('video')).map(x => ({
                    src:(x.currentSrc||x.src||'').slice(0,80),
                    dur: isFinite(x.duration)?Math.round(x.duration):0,
                    paused: x.paused, ready: x.readyState}))""")
                frames = [f.url[:80] for f in pg.frames if f != pg.main_frame]
                title = (await pg.title())[:60]
                body = await pg.evaluate("() => document.body ? document.body.innerText.slice(0,150) : ''")
            except Exception as e:
                title = "ERROR: " + str(e)[:70]
            print(json.dumps({"provider": name, "title": title, "videos": vids,
                              "iframes": len(frames), "iframe_urls": frames[:2],
                              "body": body.replace("\n", " ")[:110]}))
            await ctx.close()
        await b.close()

asyncio.run(main())
