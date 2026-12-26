"""Measure five fresh Chromium visits to the disposable candidate login page."""

import json

from playwright.sync_api import expect, sync_playwright


def main():
    samples = []
    with sync_playwright() as playwright, playwright.chromium.launch() as browser:
        for _ in range(5):
            page = browser.new_page()
            try:
                response = page.goto("http://127.0.0.1:18081/login", wait_until="load")
                assert response and response.status == 200
                expect(page.get_by_role("button", name="Sign in", exact=True)).to_be_visible()
                samples.append(page.evaluate("""() => {
                    const navigation = performance.getEntriesByType('navigation')[0];
                    return {
                        firstByteMs: Math.round(navigation.responseStart),
                        domInteractiveMs: Math.round(navigation.domInteractive),
                        loadMs: Math.round(navigation.loadEventEnd),
                        transfersBytes: navigation.transferSize + performance.getEntriesByType('resource')
                            .reduce((total, entry) => total + entry.transferSize, 0),
                    };
                }"""))
            finally:
                page.close()
    print(json.dumps(samples, indent=2))


if __name__ == "__main__":
    main()
