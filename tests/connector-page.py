"""Optional browser regression test. All requests are fulfilled locally with test HTML."""
from pathlib import Path
import re
import os
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
policy = root / "src-tauri/plugins/account-session/android/src/main/java/com/ldjx/accountmanager/ConnectorOAuth.kt"
guard = re.search(r'const val PAGE_GUARD = """(.*?)"""', policy.read_text(), re.S)[1]
fixtures = [
    ("settings/connectors", "<h2>Settings</h2>", False, True),
    ("#/settings/connectors", "", False, True),
    ("c/abc", "<div role=dialog><h2>Google Drive</h2><button>Connect</button></div>", False, True),
    ("c/abc", "<div role=button>Hubungkan</div>", False, True),
    ("c/abc", "<button>Connected</button>", False, True),
    ("c/abc", "<p>Google Drive</p><button hidden>Connect</button>", False, False),
    ("c/abc", "<button>Send</button>", False, False),
    ("c/abc", "<button>Send</button>", True, True),
    ("c/abc", "<button>Connect</button><textarea>draft</textarea>", True, False),
    ("settings/connectors", "<input type=text value=draft>", False, False),
    ("settings/connectors", "<div contenteditable=true><p>draft</p></div>", True, False),
    ("settings/connectors", "<div contenteditable=true><p><br></p></div>", True, True),
    ("settings/connectors", "<input type=password>", True, False),
    ("settings/connectors", "<input type=password hidden><input type=email hidden>", True, True),
    ("settings/connectors", "<input type=password hidden value=draft>", True, False),
    ("c/abc", "<button>Connect</button><div hidden><input type=email></div>", False, True),
    ("c/abc", "<button>Connect</button><input type=email hidden value=draft>", False, False),
    ("c/abc", "<button>Connect</button><input type=email>", True, False),
    ("settings/connectors", "<div role=progressbar></div>", False, False),
    ("settings/connectors", "<div role=progressbar hidden></div>", False, True),
    ("settings/connectors", "<div style='display:none' aria-busy=true></div>", False, True),
    ("settings/connectors", "<div aria-busy=true></div>", False, False),
    ("c/abc", "<button>Connect</button><textarea autofocus></textarea>", True, True),
    ("c/abc", "<button>Connect</button><textarea autofocus>draft</textarea>", True, False),
    ("settings/connectors", "<div data-streaming=true></div>", True, False),
    ("settings/connectors", "<input type=file>", True, False),
]
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.environ.get("CHROMIUM_PATH"), headless=True)
    ctx = browser.new_context(viewport={"width": 390, "height": 844}, is_mobile=True, service_workers="block")
    html = ""
    ctx.route("**/*", lambda route: route.fulfill(status=200, content_type="text/html", body=html))
    page = ctx.new_page()
    for index, (path, markup, explicit, expected) in enumerate(fixtures):
        html = f"<!doctype html><body>{markup}</body>"
        page.goto(f"https://muse.ai/{path}")
        if 'autofocus' in markup:
            page.locator("textarea").focus()
        if 'type=file' in markup:
            page.locator("input").set_input_files({"name": "test.txt", "mimeType": "text/plain", "buffer": b"test"})
        # Match WebView.evaluateJavascript, including the invocation appended by Kotlin.
        assert page.evaluate(guard + "(" + str(explicit).lower() + ")") is expected, index
    html = "<h2>Google Drive</h2><button>Connect</button>"
    page.goto("https://muse.ai.invalid/settings/connectors")
    assert page.evaluate(guard, True) is False
    page.goto("https://muse.ai/settings/connectors")
    ctx.set_offline(True)
    assert page.evaluate(guard, True) is False
    ctx.set_offline(False)
    # A mock server changed while Chrome was open. Only a server response
    # changes the label. Rechecking a cancelled authorization keeps Connect.
    for state in ["Connect", "Connected", "Connect"]:
        html = f"<h2>Google Drive</h2><button>{state}</button>"
        previous = page.locator("button").inner_text()
        assert page.evaluate(guard, False) is True
        assert page.locator("button").inner_text() == previous
        page.reload()
        assert page.locator("button").inner_text() == state
    browser.close()
    print(f"{len(fixtures) + 5} browser cases passed using simulated pages")
