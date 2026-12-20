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
