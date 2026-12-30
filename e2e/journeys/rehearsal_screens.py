"""Opt-in screen captures at real tournament transitions during the staging rehearsal."""
import os
from pathlib import Path
from playwright.sync_api import TimeoutError as BrowserTimeout

OUT = os.environ.get("REHEARSAL_SCREENS")
STATIC = os.environ.get("REHEARSAL_STATIC")

def open_screen(ctx):
    page = ctx.new_page()
    page.set_default_timeout(8000)
    if STATIC:
        static = Path(STATIC)
        page.route("**/*", lambda route: route.fulfill(path=static / "index.html")
                   if route.request.is_navigation_request()
                   else route.fulfill(path=static / "assets" / route.request.url.rsplit("/", 1)[-1])
                   if "/assets/" in route.request.url else route.continue_())
    return page

def capture(ctx, base, screen, path, prepare=None, widths=(360, 1440)):
    if not OUT:
        return
    folder = Path(OUT)
    folder.mkdir(parents=True, exist_ok=True)
    page = open_screen(ctx)
    try:
        for width in widths:
            try:
                page.set_viewport_size({"width": width, "height": 850})
                page.goto(base + path, wait_until="domcontentloaded")
                page.locator("main, #main-content").first.wait_for()
                if prepare:
                    prepare(page)
                page.wait_for_timeout(450)
                if page.get_by_role("heading", name="Page not found", exact=True).is_visible():
                    raise BrowserTimeout("The requested route did not render.")
                page.screenshot(path=folder / f"{screen:02}-{width}.png", animations="disabled")
                print(f"[Visual] {screen:02} {width}px body={page.evaluate('document.body.scrollWidth')}", flush=True)
            except BrowserTimeout:
                print(f"[Visual] {screen:02} {width}px did not reach the expected state", flush=True)
                if screen == 3:
                    raise
            finally:
                page.evaluate("async () => { if (document.fullscreenElement) await document.exitFullscreen(); }")
    finally:
        page.close()
