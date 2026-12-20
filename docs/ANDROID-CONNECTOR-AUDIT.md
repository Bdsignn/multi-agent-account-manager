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
