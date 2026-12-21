package com.ldjx.accountmanager

// JVM-only regression suite; no Android runtime, network, accounts, or secrets needed.
fun main() {
    var checks = 0
    fun expect(value: Boolean, label: String) {
        check(value) { label }
        checks++
    }

    val source = "https://muse.ai/settings/connectors"
    val trusted: (String) -> Boolean = { raw ->
        val uri = ConnectorOAuth.httpsUrl(raw)
        uri != null && listOf("muse.ai", "meta.ai", "meta.com").any { ConnectorOAuth.hostMatches(uri.host, it) }
    }
    val cb = "https%3A%2F%2Fmuse.ai%2Fconnectors%2Fcallback"
    val g = "https://accounts.google.com/o/oauth2/v2/auth?client_id=test&response_type=code&state=test&scope=drive&redirect_uri=$cb"
    expect(ConnectorOAuth.isGoogle(g), "Google Drive/Gmail/Calendar provider")
    expect(ConnectorOAuth.requiresSystemBrowser(g), "Google must use system browser")
    expect(ConnectorOAuth.safeAuthorization(g, trusted), "Hand off initial official Google authorize unchanged")
    expect(ConnectorOAuth.popupOrigins(g, trusted) == null, "Never embed Google")
    expect(!ConnectorOAuth.safeAuthorization("https://accounts.google.com/o/oauth2/v2/auth?client_id=test&response_type=code&redirect_uri=https%3A%2F%2Fevil.example%2Fcallback", trusted), "Reject foreign callback")
    expect(!ConnectorOAuth.safeAuthorization(g + "&redirect_uri=$cb", trusted), "Reject duplicate callback")
    expect(!ConnectorOAuth.safeAuthorization(g + "&%63ode=secret", trusted), "Never pass completion code")
    expect(!ConnectorOAuth.safeAuthorization(g + "#access_token=secret", trusted), "Never pass token fragment")
    expect(!ConnectorOAuth.safeAuthorization(g + "&client_secret=secret", trusted), "Never pass secret-bearing request")
    expect(trusted("https://l.meta.ai/auth?client_id=test&state=test"), "Preserve Meta intermediate origin")
    for (url in listOf(
        "https://github.com/login/oauth/authorize?client_id=test&state=test&redirect_uri=$cb",
        "https://github.com/apps/example/installations/new",
        "https://github.com/login?return_to=%2Flogin%2Foauth%2Fauthorize%3Fclient_id%3Dtest",
        "https://slack.com/oauth/v2/authorize",
        "https://team.slack.com/oauth/v2/authorize",
        "https://www.notion.so/v1/oauth/authorize",
        "https://www.dropbox.com/oauth2/authorize",
        "https://auth.atlassian.com/authorize",
        "https://account.box.com/api/oauth2/authorize",
        "https://discord.com/oauth2/authorize",
        "https://linear.app/oauth/authorize",
        "https://app.asana.com/-/oauth_authorize?client_id=test&redirect_uri=$cb",
    )) {
        expect(ConnectorOAuth.isAuthorization(url), "Recognize authorization: " + java.net.URI(url).host)
        expect(ConnectorOAuth.safeAuthorization(url, trusted), "Valid provider URL")
        val scope = ConnectorPopupScope()
        expect(!scope.start(url, false, trusted), "Untrusted page cannot expand popup")
        expect(scope.start(url, true, trusted), "Only official service in same account popup")
        expect(scope.allows(url), "Initial authorization allowed")
        expect(!scope.allows(g), "Google may never enter popup scope")
        expect(!scope.allows("https://evil.example/authorize"), "No arbitrary cross-origin navigation")
        scope.clear()
        expect(!scope.allows(url), "Permission ends when popup closes")
    }
    val github = ConnectorPopupScope()
    expect(github.start("https://github.com/login/oauth/authorize?client_id=test&state=test&redirect_uri=$cb", true, trusted), "GitHub opens")
    expect(github.allows("https://github.com/login"), "GitHub login uses same profile")
    expect(github.allows("https://github.com/session"), "GitHub form submission allowed")
    expect(github.allows("https://github.com/sessions/two-factor"), "GitHub 2FA allowed")
    expect(!github.allows("https://github.com.evil.example/login"), "Reject lookalike")
    expect(!github.allows("https://github.com:8443/login"), "Reject unusual port")
    expect(!github.start("https://slack.com/oauth/v2/authorize", true, trusted), "Cannot broaden a live popup")
    expect(trusted("https://muse.ai/connectors/callback?code=fake&state=test"), "Real Muse callback remains first-party")
    expect(ConnectorOAuth.isCallback("https://muse.ai/connectors/callback?code=fake&state=test"), "Callback")
    expect(ConnectorOAuth.isCallback("https://muse.ai/?aymh_complete=true"), "Recorded Meta completion marker")
    expect(ConnectorOAuth.isCallback("https://muse.ai/connectors/callback?error=access_denied&state=test"), "Cancellation callback")
    expect(!ConnectorOAuth.isAuthorization("https://service.example.org/oauth/callback?client_id=test&code=fake&state=test"), "Never treat a callback as authorization")
    expect(!ConnectorOAuth.isAuthorization("https://www.dropbox.com/file.pdf"), "Normal file remains a download")
    expect(!ConnectorOAuth.isGoogle("https://accounts.google.com.evil.example/"), "Reject lookalike Google")
    expect(!ConnectorOAuth.isGoogle("https://accounts.google.com@evil.example/"), "Reject embedded userinfo")
    expect(ConnectorOAuth.httpsUrl("https://evil.example@accounts.google.com/") == null, "Reject userinfo")
    expect(ConnectorOAuth.httpsUrl("https://accounts.google.com:8443/") == null, "Reject unexpected port")
    expect(ConnectorOAuth.requiresSystemBrowser("https://accounts.google.com:8443/"), "Never embed malformed Google host")
    expect(ConnectorOAuth.httpsUrl("http://accounts.google.com/") == null, "Reject insecure HTTP")
    expect(ConnectorOAuth.httpsUrl("intent://authorize") == null, "Reject custom scheme")
    expect(ConnectorOAuth.isLoginPage("https://cue.im/login?from=desktop"), "Preserve native login")
    expect(!ConnectorOAuth.isLoginPage(source), "Connector settings are not native login")
    val ms = "https://login.microsoftonline.com/common/oauth2/v2.0/authorize?client_id=test&response_type=code"
    expect(ConnectorOAuth.safeAuthorization(ms, trusted) && ConnectorOAuth.popupOrigins(ms, trusted) == null, "Microsoft uses browser when outside account allowlist")
    val unknown = "https://service.example.org/consent?client_id=test&redirect_uri=$cb"
    expect(ConnectorOAuth.safeAuthorization(unknown, trusted), "Unknown OAuth with trusted explicit redirect may use real browser")
    expect(ConnectorOAuth.popupOrigins(unknown, trusted) == null, "Unknown OAuth cannot extend embedded popup")
    expect(!ConnectorOAuth.safeAuthorization("https://service.example.org/consent?client_id=test&response_type=code", trusted), "Unknown OAuth without registered callback cannot hand off")
    expect(!ConnectorOAuth.safeAuthorization("https://github.com/login/oauth/authorize?redirect_uri=http%3A%2F%2Fmuse.ai%2Fcallback", trusted), "Reject HTTP callback")
    expect(!ConnectorOAuth.safeAuthorization("https://github.com/login/oauth/authorize?redirect_uri=https%3A%2F%2Fmuse.ai.evil.example%2Fcallback", trusted), "Reject callback lookalike")
    expect(ConnectorOAuth.hasAuthorizationParameters("https://unknown.example/?state=test"), "Never probe an OAuth state URL as a download")
    expect(ConnectorOAuth.hasAuthorizationParameters("https://unknown.example/?redirect_uri=$cb"), "Never probe a callback-bearing URL as a download")
    expect(!ConnectorOAuth.hasAuthorizationParameters("https://example.com/document.pdf"), "Normal file can still download")
    val invalid = ConnectorPopupScope()
    expect(!invalid.start("https://github.com/login", true, trusted), "Normal login cannot grant arbitrary navigation")
    expect(!invalid.start("https://github.com.evil.example/login/oauth/authorize", true, trusted), "Lookalike cannot grant scope")
    val entry = "https://muse.ai/"
    expect(ConnectorOAuth.browserOwnedPage(entry, source) == source, "Browser owns same first-party page")
    expect(ConnectorOAuth.browserOwnedPage(entry, g) == entry, "Never move Google authorization state out of WebView")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://l.meta.ai/?state=fake") == entry, "Do not replay redirect shim")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai/connectors/callback?code=fake") == entry, "Never export callback")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai/?other=private") == entry, "Do not export query values")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai/#/settings") == entry, "Do not export fragment")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai.evil.example/settings") == entry, "Refuse lookalike first-party hosts")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai/login") == entry, "Never replay web login route")
    expect(ConnectorOAuth.browserOwnedPage(entry, "https://muse.ai:444/") == entry, "Refuse unusual port")
    expect(ConnectorOAuth.browserOwnedPage("https://accounts.google.com/", source) == null, "Never use Google as first party for embedded connector")
    expect(ConnectorOAuth.browserOwnedPage("http://muse.ai/", source) == null, "Reject insecure provider entry")
    expect(ConnectorOAuth.browserOwnedPage("https://muse.ai/?state=fake", source) == null, "Reject OAuth state in entry")
    expect(ConnectorOAuth.isGitHubTokenSettings("https://github.com/settings/tokens/new"), "Manual token settings is a different route from authorize")
    expect(ConnectorOAuth.isGitHubTokenSettings("https://github.com/settings/personal-access-tokens/new"), "Official fine-grained GitHub page")
    expect(!ConnectorOAuth.isGitHubTokenSettings("https://github.com.evil.example/settings/tokens/new"), "Reject token settings lookalike")
    expect(!ConnectorOAuth.isGitHubTokenSettings("https://github.com/settings/tokens/new?access_token=fake"), "Reject token-bearing URL")
    expect(!ConnectorOAuth.isGitHubTokenSettings("https://github.com/settings/tokens/new#code=fake"), "Reject token fragment")
    expect(!ConnectorOAuth.isGitHubTokenSettings("https://github.com/settings/profile"), "No unrelated settings scope")
    val pending = ConnectorReturnState()
    val chooser = "https://accounts.google.com/AccountChooser?continue=https%3A%2F%2Fmuse.ai"
    expect(ConnectorOAuth.isGoogleChooser(chooser), "Chooser is a browser step, not an authorization callback")
    expect(ConnectorOAuth.isGoogleChooser("https://accounts.google.com/v3/signin/accountchooser"), "Modern chooser")
    expect(!ConnectorOAuth.safeAuthorization(chooser, trusted), "Never relay the chooser as an OAuth URL")
    val barePost = "https://accounts.google.com/o/oauth2/v2/auth"
    fun route(raw: String, get: Boolean = true, page: String = source) =
        ConnectorOAuth.museAuthorizationRoute(page, raw, get, trusted)
    val direct = ConnectorOAuth.AuthorizationRoute.AUTHORIZE
    val restart = ConnectorOAuth.AuthorizationRoute.OPEN_MUSE
    val blocked = ConnectorOAuth.AuthorizationRoute.BLOCK
    for (raw in listOf(g, g.replace("/v2/auth", "/auth"), g.replace("muse.ai", "www.muse.ai"),
        g + "&include_granted_scopes=true&access_type=offline&prompt=consent%20select_account",
        g + "&code_challenge=example&code_challenge_method=S256",
        g.replace("scope=drive", "scope=https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fdrive.file+openid"))) {
        expect(route(raw) == direct, "Start at Google's authorize endpoint")
        expect(route(raw, page = "https://muse.ai/c/chat") == direct, "Popup over a Muse chat")
        expect(route(raw, get = false) == restart, "Never convert POST or unknown method into GET")
    }
    for (raw in listOf(chooser, barePost, g.substringBefore("&redirect_uri="), g.replace("&state=test", ""),
        g.replace("response_type=code", "response_type=token"), g.replace("state=test", "state="),
        g.replace("/v2/auth", "/v2/auth/"), g.replace("/v2/auth", "/signin/oauth"),
        g.replace("muse.ai", "l.meta.ai"), g + "&state=second", g + "&%73tate=second",
        g + "&code_verifier=fake", g + "&continue=fake", g + "&login_hint=example",
        g + "&authuser=1", g + "&", g + "%3Fextra%3D1", g + "%23fragment")) {
        expect(route(raw) == restart, "No forwarding of nonportable Google URLs")
    }
    for (page in listOf("https://l.meta.ai/", "https://muse.ai/login", "https://muse.ai/auth",
        "https://muse.ai/?state=example", "https://www.youtube.com/")) {
        expect(route(g, page = page) != direct, "Google launch requires a verified Muse UI origin")
    }
    for (raw in listOf(g.replace("muse.ai", "muse.ai.example.org"), g + "&redirect_uri=$cb",
        g + "&code=example", g + "#token", g + "&client_secret=example", g + "&access_token=example",
        g.replace("accounts.google.com", "accounts.google.com.evil.org"), g.replace("https:", "http:"),
        g.replace(".com/o/", ".com:9443/o/"))) {
        expect(route(raw) == blocked, "Reject malformed, foreign or completed authorization")
    }
    expect(ConnectorOAuth.museAuthorizationRoute(source, g, true) { false } == blocked, "Require active provider policy")
    expect(ConnectorOAuth.museAuthorizationRoute(source, g.replace("muse.ai", "youtube.com"), true) { true } == restart,
        "An allowed media origin is not a Muse callback origin")
    val providers = listOf(
        "github.com/login/oauth/authorize", "slack.com/oauth/v2/authorize",
        "api.notion.com/v1/oauth/authorize", "www.dropbox.com/oauth2/authorize",
        "auth.atlassian.com/authorize", "account.box.com/api/oauth2/authorize",
        "accounts.spotify.com/authorize", "discord.com/oauth2/authorize",
        "www.linkedin.com/oauth/v2/authorization", "gitlab.com/oauth/authorize",
        "bitbucket.org/site/oauth2/authorize", "zoom.us/oauth/authorize",
        "linear.app/oauth/authorize", "app.asana.com/-/oauth_authorize",
        "trello.com/1/authorize", "www.figma.com/oauth/authorize",
        "airtable.com/oauth2/v1/authorize", "app.hubspot.com/oauth/authorize",
        "x.com/i/oauth2/authorize", "login.microsoftonline.com/common/oauth2/v2.0/authorize",
        "login.live.com/oauth20_authorize.srf", "appleid.apple.com/auth/authorize",
        "login.salesforce.com/services/oauth2/authorize", "example.okta.com/oauth2/default/v1/authorize",
        "example.auth0.com/authorize", "custom-relay.example.org/authorize",
    )
    for (endpoint in providers) {
        val request = "https://$endpoint?client_id=test&response_type=code&state=test&redirect_uri=$cb"
        expect(route(request) == direct, "Preserve initial request for $endpoint")
        expect(route(request, get = false) == restart, "Do not replay a POST for $endpoint")
        expect(route(request + "&code=example") == blocked, "Do not pass back a completion for $endpoint")
        expect(route(request.replace(cb, "https%3A%2F%2Fexample.org%2Fdone")) == blocked, "Foreign callback for $endpoint")
        expect(route(request + "&state=duplicate") == restart, "Reject duplicate fields for $endpoint")
        expect(route(request + "&code_verifier=example") == restart, "Never forward verifier for $endpoint")
        val allowInPopup = !ConnectorOAuth.requiresSystemBrowser(request) && !endpoint.startsWith("custom-relay.")
        expect((ConnectorOAuth.popupOrigins(request, trusted) != null) == allowInPopup, "Correct browser selection for $endpoint")
    }
    expect(route("https://github.com/login/oauth/authorize?state=example&client_id=test&redirect_uri=$cb") == direct,
        "Provider default authorization code flow")
    expect(route("https://custom-relay.example.org/authorize?state=example&client_id=test&redirect_uri=$cb") == restart,
        "Custom relay must identify the code flow")
    for (raw in listOf(g, chooser, barePost, "https://accounts.google.com/o/oauth2/auth")) {
        expect(ConnectorOAuth.canRestartMuseGoogle("muse", raw, trusted), "Can restart at first-party Muse")
        expect(!ConnectorOAuth.canRestartMuseGoogle("custom", raw, trusted), "Never open Muse for a different provider")
    }
    for (raw in listOf(barePost.replace(".com/", ".com.evil.org/"), barePost + "#fragment",
        "https://accounts.google.com/login", g.replace(cb, "https%3A%2F%2Fother.example%2Fcallback"),
        g + "&code=example", chooser + "&code=example", source, "https://github.com/login/oauth/authorize")) {
        expect(!ConnectorOAuth.canRestartMuseGoogle("muse", raw, trusted), "Reject unrelated navigation or completion")
    }
    for (bad in listOf(
        chooser.replace(".com/", ".com.evil.org/"), chooser.replace("https:", "http:"),
        chooser.replace(".com/", ".com:8443/"), chooser + "&code=example", chooser + "#fragment",
        "https://accounts.google.com/AccountChooser/redirect", "https://muse.ai/accountchooser",
    )) expect(!ConnectorOAuth.isGoogleChooser(bad), "Reject lookalike or callback")
    val chrome = "com.android.chrome"
    val own = "id.airdropnexgen.multimuse"
    expect(ConnectorOAuth.browserCandidates(true, "default", "tabs", own) == listOf(chrome, "default", "tabs"), "Prefer Chrome for Muse Google; fallback on failure")
    expect(ConnectorOAuth.browserCandidates(true, chrome, chrome, own) == listOf(chrome), "No duplicate launches")
    expect(ConnectorOAuth.browserCandidates(false, "default", "tabs", own) == listOf("default", "tabs"), "No forced Chrome for other providers")
    expect(ConnectorOAuth.browserCandidates(false, own, "android", own).isEmpty(), "No self/chooser dispatch")
    expect(ConnectorOAuth.browserCandidates(true, null, null, own) == listOf(chrome), "Explicit launch without a default")
    expect(ConnectorOAuth.museBrowserEntry(source) == source, "Static connector settings route")
    expect(ConnectorOAuth.museBrowserEntry(source + "?lang=id") == source, "Never export query parameters")
    for (u in listOf("https://muse.ai/c/private-id", source + "?state=fake", source + "#access_token=fake", g,
        "https://muse.ai/login", "https://example.org/settings", "https://muse.ai/oauth/authorize")) {
        expect(ConnectorOAuth.museBrowserEntry(u) == entry, "No conversation or OAuth data exported")
    }
    val foreground = MuseForegroundCheck()
    expect(!foreground.take(1, source), "Ordinary focus event should not reload")
    foreground.arm(1, "muse", source)
    expect(foreground.take(1, source), "Direct Chrome round trip with no app launch ticket")
    expect(!foreground.take(1, source), "Resume + focus only revalidates once")
    foreground.arm(1, "muse", source)
    expect(!foreground.take(2, source), "Never refresh another profile with the same URL")
    foreground.arm(2, "muse", source)
    expect(!foreground.take(2, entry), "Navigation cancels the foreground check")
    foreground.arm(2, "muse", source)
    foreground.clear()
    expect(!foreground.take(2, source), "Release clears the pending check")
    foreground.arm(2, "custom", source)
    expect(!foreground.take(2, source), "No global behavior change for custom sites")
    for (url in listOf(g, "https://muse.ai.evil.com/", "http://muse.ai/", "https://muse.ai:444/",
        "https://muse.ai/auth/start", "https://muse.ai/settings/oauth2/", "https://muse.ai/signin",
        "https://muse.ai/connectors/callback", "https://meta.ai/", source + "?state=fake", source + "#code=fake")) {
        foreground.arm(2, "muse", url)
        expect(!foreground.take(2, url), "Never auto-refresh a login, unauthorized origin or callback")
    }
    for (url in listOf(entry, "https://www.muse.ai/settings", "https://muse.ai/c/123", entry + "#/settings/connectors")) {
        foreground.arm(3, "muse", url)
        expect(foreground.take(3, url), "Permit a scoped UI check on a Muse page")
    }
    pending.begin(1, source, 100)
    expect(pending.consume(1, 101) == null, "No refresh before leaving app")
    expect(pending.isPending(), "Still waiting for real browser visit")
    pending.markPaused()
    expect(pending.consume(1, 500) == source, "Refresh original page once on return")
    expect(pending.consume(1, 501) == null, "Duplicate resume ignored")
    pending.begin(1, source, 1000)
    pending.markPaused()
    expect(pending.consume(2, 1200) == null, "Account/view switch invalidates refresh")
    expect(!pending.isPending(), "Stale visit discarded")
    pending.begin(2, source, 1000)
    pending.markPaused()
    expect(pending.consume(2, 602_000) == null, "Expired visit ignored")
    pending.begin(3, source, 1000)
    pending.clear()
    expect(pending.consume(3, 1500) == null, "Failed launch or canceled session")
    pending.begin(3, source, 500)
    pending.markPaused()
    expect(pending.consume(3, 499) == null, "Invalid clock ignored")
    val activation = ConnectorPopupActivation()
    expect(!activation.consume(false, 1000), "Reject unsolicited async popup")
    activation.recordTap(1000)
    expect(activation.consume(false, 5000), "Allow async popup after authenticated page tap")
    expect(!activation.consume(false, 5010), "One async popup per tap")
    activation.recordTap(1000)
    expect(!activation.consume(false, 13001), "Expire old tap")
    activation.recordTap(8000)
    expect(!activation.consume(false, 7000), "Reject clock anomaly")
    activation.recordTap(1000)
    activation.clear()
    expect(!activation.consume(false, 1001), "Navigation or account switch clears popup grant")
    expect(activation.consume(true, 1001), "Normal browser gesture stays supported")
    println("Connector OAuth: $checks checks passed")
}
