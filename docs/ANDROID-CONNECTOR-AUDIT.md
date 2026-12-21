# Android connector audit (Multi Muse 0.9.6)

## Findings and correction

- The old Android navigation handler special-cased Google and intercepted other unrecognized cross-origin pages as file downloads. A speculative GET could consume a single-use OAuth request or discard the consent page. The new general routing checks OAuth intent before considering file links, with explicit browser/download choices for ambiguous external links.
- Google sign-in and grants must use a real browser rather than a scripted WebView. Android now launches the original authorization URL from the owning account activity using the user's browser (Custom Tabs when available). It preserves the original query; it does not transfer cookies, change the redirect URI, read tokens or assume a grant succeeded.
- Custom Tabs and isolated WebViews have different cookie stores. If the callback requires the website login/session in the browser, use **Account page** in the connection dialog, sign in to the same provider account, and repeat Connect in that browser. Return to Multi Muse after the website confirms completion.
- Previously, returning to the account view resumed the identity probe without reloading the provider page, leaving its connector state stale. A browser visit now triggers a one-time refresh when the app really resumes, the exact account generation still matches, and the original page is still active. Cancel, expiry and account switching are not considered success. Existing trusted popup callback pages retain the opener and the same account profile; when the popup closes, the same page can be refreshed.
- Native Cue/Hark account sign-in callbacks are retained for their dedicated login page. Custom-scheme callbacks must come from the owning main frame and match their provider. A foreign callback is not replayed as a download.
- Account proxy settings do not automatically apply to an external browser. The connection dialog discloses this when an account uses a proxy.

## Regression suite

`tests/connector-oauth.kt` is a JVM-only policy and return-state test suite. With a Kotlin 2.x compiler and Java installed:

```sh
kotlinc src-tauri/plugins/account-session/android/src/main/java/com/ldjx/accountmanager/ConnectorOAuth.kt tests/connector-oauth.kt -include-runtime -d /tmp/mm-connectors.jar
java -jar /tmp/mm-connectors.jar
node --test tests/*.test.mjs
```

Test cases cover authorization URL recognition (Google, Microsoft, GitHub, Slack, Notion, Dropbox, Atlassian, Box, Discord, generic OAuth), same-origin popups, invalid URLs, callback/cancellation recognition, and single-use return state, expiration and account switching.

## Device verification still required

Install the updated APK over the previous build, open a signed-in test account, connect a provider in a browser, wait for the provider confirmation, return, and inspect the website's actual connector status. Also test canceled consent, incorrect browser account, denied scopes, switching accounts, and normal file downloads. Repeat for each real service you use. No production OAuth account or physical Android device was available during this audit. This change fixes shared Android navigation and status-refresh behavior, not the remote providers' code or OAuth policies. It does not promise that unsupported, revoked, administratively blocked, or session-bound grants will succeed. Desktop and iOS behavior was examined but this patch is specific to the Android APK.

## v0.9.7 — browser-owned OAuth, site icons, persistent location

Report: Google authorization could not be completed after an OAuth request was handed from the isolated Android account WebView into the phone browser.

* Recognized external authorization now opens the configured provider's clean HTTPS origin in the actual phone browser, not a WebView-generated authorization URL. This keeps site login, user consent, and callback in one browser cookie/storage context. The user signs in to the same provider account and starts the connector there. The native browser menu (⋮ → Connect in phone browser) provides the same path even if an unusual connector does not expose an OAuth URL to the WebView. Cue/Hark's separately registered native account-login flow is retained.
* Browser return checks the active account generation and same trusted host, closes the popup, and reloads without the normal page cache. It does not mark a connection successful based on activity resume. The actual website remains authoritative.
* New/custom AI sites discover their public favicon or Apple touch icon with bounded HTTPS requests, redirect validation, public DNS IP filtering/pinning, and no account cookies. Cached verified image data is used in the provider list, preview, and account avatar fallback, with initials retained when a site cannot supply a valid public image.
* Android account-browser simulated location survives restarts until explicitly disabled. Current and newly opened internal browser pages receive the saved coordinates. Consent is required per document; geolocation permission queries and watch updates reflect the simulated state. The browser menu can test the active page's geolocation. Device GPS, external browsers, IP address, and other native applications are unaffected.

### Verification boundary
Automated tests exercise connector classification, clean entry generation, callback/return generation isolation, geolocation consent and watch updates, favicon URL handling, validation and caching. Actual Google Drive authorization still requires the user's own Muse and Google accounts in the phone browser; server-side OAuth configuration, consent refusal, Workspace policy, or provider outages cannot be fixed by this client. Do not report Connected until Muse reports it.

## v0.9.8 — upstream v0.9.6 integration and central location

Merged upstream main/tag v0.9.6 (`9cd065a78c126c54e4e81cc088e701eed14d4734`) into the Multi Muse fork. Keep the Multi Muse Android package ID, branding, Indonesian UI, custom providers, and fork-only release checks. The upstream sponsor README workflow is intentionally not included; upstream community branding is not restored. New installs default to disabled telemetry; welfare lookups use only the configured sync server rather than the upstream official server.

* OAuth: preserve upstream account profile and popup navigation for allowlisted non-Google providers. Recognize a callback or an approved popup's return to the original provider, then refresh the original still-active account view after closure (including the explicit close button). For Google, approved provider website login and fresh authorization must stay in the actual system browser; no raw WebView authorization state, code, or login token is forwarded. Never invent a Connected status.
* Location: remove the separate toolbar/browser location test option. A single explicit setting in the manager provides 250 offline country/territory points, exact manually entered coordinates, and worldwide address/city/postcode searches through the Android Geocoder service. The address and coordinate selected by the user are saved to the app's private preferences and applied to open and new internal HTTPS account pages. An active location changes automatically when a search result or country is selected. Site permission is required; no device GPS mock, IP change, external browser modification, or access to the user's actual location.
* Register the custom website icon and geocoding commands in Tauri's explicit manager permissions. The previous favicon command was registered in the Rust handler but lacked the generated capability allowance.
* Correct parsing of Android release tags and validate platform-specific release assets in the fork updater. Publish a plain-version latest.json manifest with Android URL, size and SHA-256 so older Multi Muse APKs can discover the update in-app.

The Google Drive production transaction and Android Geocoder availability require a real phone and the user's own provider session. Geocoding is service-dependent; if an address is not found, use exact coordinates. No claim is made that third-party websites that use IP or account-region signals will report the simulated coordinate.

### v0.9.8 follow-up: asynchronous popups and user browser sessions

A user recording demonstrated a Google account chooser followed by the signed-out Muse landing page and a connection error in the app. This shows why forwarding the WebView-started consent URL fails: the receiving browser has a different first-party session. The connector flow must be entirely initiated within the logged-in browser; the app only refreshes and checks the active site on return. Historical chat cards do not prove current connection status.

The main WebView now allows a bounded asynchronous popup from a verified active account page after a recent real tap; a single grant is consumed, expires after 12 seconds, and is cleared on navigation or account switch. Empty popups expire after 25 seconds. The toolbar Connect action provides a fallback for inaccessible buttons, including GitHub, and starts a fresh visit to the account provider rather than replaying authorization state. The original profile allowlist and separate native account callbacks remain intact. The user must authorize in the actual website using the same provider identity. This is not a guarantee of third-party consent, account eligibility, or availability.

## v0.9.9 — restore the original connector UI and separate the authorization routes

Regression confirmed from two device recordings: at 0:14 in the old recording the real Google chooser opens; at 0:18 the browser is on the signed-out Muse page. The newer recording shows the additional app dialog at about 0:01 and 0:24 while an intermediate Meta popup is displayed; it then navigates to the logged-out Muse home instead of the real authorization destination. It also shows the app reloading to a blank/skeleton chat on return. The v0.9.8 extra button and site-home restart dialog are removed. The user's website Connect button initiates the actual flow.

- Trusted provider pages and Meta link intermediaries remain in the upstream account profile, without an unsolicited GET or conversion to a download. A real, recently tapped popup may temporarily visit a recognised official non-Google OAuth service (GitHub, Slack, Notion, Dropbox, etc.) with a verified first-party redirect when explicitly supplied. The scope is one service, one popup, one account; it does not add domains to the main account allowlist. The authorization page has no app download bridge, simulated-location injection or identity probe. Callback and window.opener remain native.
- Google's official initial authorization navigation uses a real system browser as before, without modifying parameters, passing credentials, intercepting the response, changing redirect URI, impersonating the provider, or injecting scripts into Google. The original child popup stays alive until return, rather than falsely signaling cancellation before consent. Direct browser routing also applies to recognized browser-required or validated external OAuth requests outside the account allowlist.
- Returning from the browser is not proof of success. Give the site time to consume its own return/close handling; make one guarded actual page recheck, never replay a completion URL, never reload another account or a changed page, and cancel the recheck on a new user interaction. No new toolbar controls, instructions dialog or success toast. Internal callback still works through the website's own opener/redirect, with a delayed recheck when a callback was observed.
- In the recorded Google flow the phone browser lacked the active Muse website session. An external browser and an isolated WebView cannot share account cookies automatically. If the official Muse server requires that browser to be signed into Muse, the same Muse account must be logged in there once. Without a Muse-owned verified callback or documented first-party session handoff, the Android app cannot guarantee the server-side transaction. Account proxy/location inside Multi Muse do not apply to the phone browser. A historical chat card is not authoritative connector state.
- Google policy: https://developers.google.com/identity/protocols/oauth2/policies ; verified HTTPS Auth Tab callback requirements: https://developer.android.com/reference/androidx/browser/auth/AuthTabIntent ; GitHub web OAuth: https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps .

A real signed-in phone test remains required for Google Drive, GitHub and all production connectors. This audit verifies the client routes, not a successful human login or remote service grant.

## v0.9.10 — browser-owned connection, real popup forms, exact-account refresh

Evidence reviewed on 2026-12-21: in the 72-second phone recording the Google permission
screen is reached at 0:16; at 0:20 the browser has redirected to a signed-out Muse
first-party page. At 1:08–1:10 a fresh Muse chat query checks connection state and
reports Drive is not connected. The recording does not show a completed website
grant. The user separately confirmed the official Chrome flow works, but the app
still does not detect the connection. Thus a Google permission screen or a return
from the browser must not be considered a successful Muse connector.

The underlying source still reports version 0.9.6, commit
`9cd065a78c126c54e4e81cc088e701eed14d4734`. Upstream
[issue #86](https://github.com/ldjx7/multi-agent-account-manager/issues/86)
independently documents the Android GitHub token-entry window failing to open.
A possible client-side cause is independently confirmed in code: an about:blank
child populated by window.opener remains invisible because normal URL commit
visibility is skipped. A bounded, boolean-only probe now reveals a real interactive
same-origin form after checking the original opener and account profile.
The probe does not inspect input values, capture tokens, or treat an empty window
as successful. The official GitHub token settings link can open in the user's
browser while keeping an existing visible form alive.

- Authenticated connector routes requiring a real browser now navigate to the current
  normal first-party page (or the configured HTTPS entry) in the full browser. No
  WebView-issued OAuth transaction, query/fragment, callback, or session credential
  is transferred. The browser must own the official site's Connect operation from
  beginning to end. If necessary, tap that existing Connect control in the website;
  the app adds no toolbar, restart dialog, or fake status. The browser must be
  signed into the same exact Muse account/agent. It cannot automatically inherit the
  app-only proxy, location or isolated WebView cookies.
- When the browser visit returns to the same account view, request fresh first-party
  state immediately, rather than after a task that can be canceled by the next touch.
  The existing Refresh button bypasses normal cache and does not target an invisible
  abandoned popup. A genuine visible popup closure also requests a guarded site recheck.
  No reload of a callback or different account.
- Existing native account-login flow and per-account isolation remain. Redacted log
  events under the tag `MuseConnector` report only routing and refresh outcomes,
  not URLs, identities, request parameters, form values, cookies or tokens.

Acceptance device test: (1) open the same Muse account in Multi Muse and the
actual Chrome browser; (2) use the original Connect button in Multi Muse, finish the
official website's Connect flow in Chrome, verify the connector in Muse Settings,
then return to the same account in Multi Muse and verify Settings reflects Connected;
(3) ask Muse to list one non-sensitive test file, not simply inspect an old chat card;
(4) repeat GitHub and other services, including cancel, account switch, and denied
permission. If the official Chrome Settings shows Connected while a fresh APK
Settings page still shows disconnected for that exact account/agent, the cause
requires further real-device/provider-side investigation. Do not infer success from
the browser activity lifecycle, an old message, or the receipt of a Google consent.
No production OAuth credentials, session exports, or private callback APIs are
needed or requested. The Google policy and true browser isolation are documented at
https://developers.google.com/identity/protocols/oauth2/policies and
https://developer.chrome.com/docs/android/custom-tabs.

## v0.9.11 — Google Drive in an external browser on Android

The Google account chooser, consent, and the final Muse connector status are three
separate events. Multi Muse can observe the lifecycle of its own WebView. Only Muse
can confirm that a particular account and agent can use a connector.

### Findings

1. In 0.9.10, a top-level Google navigation could reach a Custom Tab before the
   asynchronous identity check finished. The destination depended on timing and
   whether the site used a popup. The phone browser could return to signed-out Muse.
2. Opening Chrome independently did not create a pending visit. Returning to the
   same WebView or restoring a parked page could leave the old connector UI intact.
3. Some Google chooser URLs lack standard authorization parameters. Android also
   skips shouldOverrideUrlLoading for POST. Both paths could end with a failed
   navigation. See [Android WebViewClient](https://developer.android.com/reference/android/webkit/WebViewClient).
4. Immediate restoration of normal caching in onPageFinished did not cover
   requests made by the site just after the load event. A fresh page is still
   subject to the website's own storage, service workers and server responses.

### Changes

For a recognized Muse Google connection, open a clean first-party page in regular
Chrome when available, with a fallback to the default browser. Only carry a static
settings path if already in use. Strip query strings, fragments and conversation
paths. A guarded recovery for a recent tap or a bound popup never replays a POST.
The browser must finish the official Muse connection in its own signed-in session.
If it opens the home page, use Settings → Connectors → Google Drive in Chrome.
Do not forward form data, account identifiers, WebView credentials or callbacks.
There is no new app dialog, button, permission to enumerate accounts, or success flag.

On return, require the same live account generation, page, focus and ownership.
An independent browser visit or restored page can trigger a check of a visible
connector. A boolean-only page check protects unsent text, active files, login
forms, streaming and media. Allow one delayed guard check for a late visible
frame. New taps, navigation, pause or a different profile invalidate the check.
Use LOAD_NO_CACHE temporarily on a fresh Muse page or refresh. Restore the normal
cache mode 3.5 seconds after Muse page completion with a 15-second initial fallback.
The existing manual Refresh remains available. A separate one-line upstream change
uses the platform HTTP client builder in welfare.rs (ldjx7 version 0.9.7).

### Reproduction and limits

Run the Kotlin and Node commands above. With Python Playwright and Chromium installed,
the following offline browser tests use the actual page guard. CHROMIUM_PATH can name
an existing Chromium executable.

```sh
python3 tests/connector-page.py
python3 tests/connector-roundtrip.py
```

235 Kotlin checks, 11 Node tests, 26 page cases and 11 isolated two-context
simulations passed. The simulations include signed-out return, selection only,
decline, failed grant, approved app and independent visits, revocation, account and
agent mismatches, and a grant visible only in the browser. They model the server
and lifecycle. They cannot establish the actual scope of a Muse grant. No live
Google consent or physical Android phone was used.

On a phone, confirm Chrome's current status first. Return to the same signed-in
account and agent in Multi Muse and verify Settings → Connectors in a fresh view.
Use a disposable, non-sensitive test file to check actual Drive access. Do not
revoke a working grant to test the update. If a fresh check still differs from
Chrome, the next diagnostic is the actual service response for that client context.
Do not treat a completed browser visit as authorization.

## v0.9.12 — preserve the connector request

The 0.9.10 handler substituted a first-party page when Muse opened a popup or
the asynchronous login probe had completed. In 0.9.11 every recognized Google
request took that path. A valid request could therefore go to a home or login
page without reaching the consent service. This affects more than Google.

* Keep providers supported in the existing scoped popup with the original
  opener, callback and isolated account. Keep manual GitHub settings separate.
* For browser-based flows, a verified Muse document may open the initial
  HTTPS authorization GET in a regular Custom Tab. Prefer Chrome, then another
  installed browser. Preserve the original request, including the requested
  scopes and state. Require an explicit Muse callback matching the provider's
  declared callback origins as well as the account policy. Media origins
  allowed for page rendering cannot serve as external authorization callbacks.
* Check the endpoint and supported parameters before handing off. Reject
  foreign callbacks and completed transactions. A nonportable request such
  as a POST or intermediate Google chooser can restart at the official site.
  Never convert a form to GET, relay an authorization result, copy a session
  or set a local success flag. The official provider handles authorization.
* Keep the popup until the browser returns. Refresh only the current owned
  profile, protecting unsent forms even on the delayed popup close path.
  Empty hidden sign-in inputs no longer block the refresh.

### Verification

The commands above passed 471 Kotlin assertions, 11 Node tests, 31 Chromium
page cases and 15 two-context simulations. The JVM suite covers Google plus 26
other example endpoints. These are routing fixtures, not live integrations.
The browser simulations check a read of random fixture data before authorization,
before refresh and after refresh. The read is denied for a mismatched account
or agent, a revoked or declined grant and browser-only or opener-bound grants
that did not transfer. All requests are served by local test doubles.

A separate local comparison compiled the activity routing methods from each
version with stub Android services. It exercised Google, Microsoft and a
custom relay in the main frame and popup before and after the login probe.
The initial URI reached the browser unchanged in 3/12 cases on 0.9.10,
2/12 on 0.9.11 and 12/12 on 0.9.12. This measures navigation only.

### Real acceptance criterion

In the same Muse account and agent, complete consent and request a harmless
read of an authorized test resource, such as a file containing a unique value
that was never supplied in chat. A changed label or returning to the app is
insufficient. No physical phone or production grant was available for this
build. A provider that requires a shared browser session or a callback to the
original window can still require the entire flow inside the same browser.
Unsupported callback origins and custom connector forms require provider-specific
validation. A client-side refresh cannot grant access.
