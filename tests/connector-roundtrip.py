"""Offline model for browser-owned authorization with two isolated Chromium contexts.

Uses the APK's real page reload guard. Android lifecycle, the identity provider,
the network and the server-side scope of a grant are modeled, not live.
No credentials, Google pages, test accounts or external connections are used.
"""
import os
from pathlib import Path
import re
import uuid
from urllib.parse import urlsplit

from playwright.sync_api import sync_playwright

repo = Path(__file__).resolve().parents[1]
source = repo / "src-tauri/plugins/account-session/android/src/main/java/com/ldjx/accountmanager/ConnectorOAuth.kt"
guard = re.search(r'const val PAGE_GUARD = """(.*?)"""', source.read_text(), re.S)[1]
site = "https://muse.ai"
provider = "https://consent.example.test"
same = ("account-A", "agent-1")
# normal logged-in browser, tapped in APK, outcome, expected APK state
cases = [
    ("recorded signed-out landing", None, True, "old-flow", False),
    ("browser needs Muse login", None, True, "login", False),
    ("chooser only", same, True, "choose", False),
    ("consent declined", same, True, "decline", False),
    ("grant unavailable", same, True, "unavailable", False),
    ("browser initiated from app", same, True, "approve", True),
    ("direct Chrome visit", same, False, "approve", True),
    ("different account", ("account-B", "agent-1"), True, "approve", False),
    ("different agent", ("account-A", "agent-2"), False, "approve", False),
    ("access revoked in Chrome", same, False, "revoke", False),
    ("browser-only grant even after reload", same, True, "local-only", False),
    ("direct grant bound to initiating account", same, True, "handoff", True),
    ("direct grant from a different account", ("account-B", "agent-1"), True, "handoff", False),
    ("direct grant requires browser opener", same, True, "opener-required", False),
    ("direct grant blocked after denial", same, True, "denied-handoff", False),
]


def simulate(browser, label, identity, explicit, outcome, expected):
    sessions = {"apk": same, "browser": identity}
    grants = {same} if outcome == "revoke" else set()
    reads = {"apk": 0, "browser": 0}
    visits = set()
    sample = uuid.uuid4().hex
    handoff = outcome in ("handoff", "opener-required", "denied-handoff")

    def check_read(page, allowed):
        # Assert the protected operation independently of all UI labels. This
        # test-only endpoint is fulfilled locally and never exists on the real site.
        result = page.evaluate("""async () => {
          const response = await fetch('/fixture/read', {cache: 'no-store'});
          return [response.status, await response.text()];
        }""")
        assert result == ([200, sample] if allowed else [403, "Denied"]), (label, result[0])

    def respond(route, surface):
        url = urlsplit(route.request.url)
        who = sessions[surface]
        def html(body):
            route.fulfill(status=200, content_type="text/html", body="<!doctype html>" + body)

        if url.hostname == "consent.example.test" and surface == "browser":
            if url.path == "/choose":
                return html('<a href="/confirm">Choose</a>')
            if url.path == "/confirm":
                return html(f'<a href="{site}/finish">Approve</a><a href="{site}/">Decline</a>')
        if url.hostname != "muse.ai":
            return route.abort()
        if url.path == "/fixture/read":
            permitted = who in grants or (surface, who) in grants
            return route.fulfill(status=200 if permitted else 403, body=sample if permitted else "Denied")
        if who is None:
            return html("<h1>Log in or create an account</h1>")
        if surface == "browser" and url.path == "/finish":
            if outcome == "handoff" and who == sessions["apk"] and "apk" in visits:
                grants.add(who)
            elif surface in visits and outcome != "unavailable":
                grants.add((surface, who) if outcome == "local-only" else who)
            return html('<a href="/">Check</a>')
        if surface == "browser" and url.path == "/disconnect":
            grants.discard(who)
            return html('<a href="/">Check</a>')
        if url.path == "/":
            visits.add(surface)
            reads[surface] += 1
            granted = who in grants or (surface, who) in grants
            button = "Connected" if granted else "Connect"
            destination = "/disconnect" if granted else provider + "/choose"
            return html(f'<h2>Google Drive</h2><form action="{destination}"><button>{button}</button></form>')
        return route.abort()

    contexts = []
    pages = []
    for surface in sessions:
        context = browser.new_context(service_workers="block", is_mobile=True, viewport={"width": 390, "height": 844})
        contexts.append(context)
        def bind(name):
            return lambda route: respond(route, name)
        context.route("**/*", bind(surface))
        page = context.new_page()
        page.set_default_timeout(3500)
        pages.append(page)
    app, chrome = pages
    app.goto(site)
    before = app.locator("button").inner_text()
    check_read(app, outcome == "revoke")
    chrome.goto(provider + "/choose" if handoff or outcome == "old-flow" else site)
    if not handoff and outcome not in ("old-flow", "login"):
        chrome.locator("button").click()
    if outcome not in ("revoke", "login"):
        chrome.get_by_text("Choose", exact=True).click()
        if outcome != "choose":
            chrome.get_by_text("Decline" if outcome in ("decline", "denied-handoff") else "Approve", exact=True).click()
    if identity is None:
        assert chrome.locator("h1").inner_text().startswith("Log in"), label
    if outcome in ("approve", "unavailable", "revoke", "local-only"):
        chrome.get_by_text("Check", exact=True).click()
        assert chrome.locator("button").inner_text() == (
            "Connected" if outcome in ("approve", "local-only") else "Connect"
        ), label
    app.bring_to_front()
    assert app.locator("button").inner_text() == before and reads["apk"] == 1, label
    check_read(app, expected)
    assert app.evaluate(guard, explicit) is True, label
    app.reload()
    assert reads["apk"] == 2, label
    assert app.locator("button").inner_text() == ("Connected" if expected else "Connect"), label
    check_read(app, expected)
    for context in contexts:
        context.close()
    print("PASS", label)


with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.environ.get("CHROMIUM_PATH"), headless=True)
    for case in cases:
        simulate(browser, *case)
    browser.close()
    print(f"{len(cases)} two-context browser simulations passed")
