package com.ldjx.accountmanager

// JVM-only regression suite; no Android runtime, network, accounts, or secrets needed.
fun main() {
    var checks = 0
    fun expect(value: Boolean, label: String) {
        check(value) { label }
        checks++
    }

    val source = "https://muse.ai/settings/connectors"
    val g = "https://accounts.google.com/o/oauth2/v2/auth?client_id=test&response_type=code&state=test&scope=drive"
    expect(ConnectorOAuth.isGoogle(g), "Google Drive/Gmail/Calendar provider")
    expect(ConnectorOAuth.externalAuthorization(g, source, true), "Google authorization never embeds, including wildcard providers")
    for (url in listOf(
        "https://login.microsoftonline.com/common/oauth2/v2.0/authorize?client_id=test&response_type=code",
        "https://github.com/login/oauth/authorize",
        "https://slack.com/oauth/v2/authorize",
        "https://www.notion.so/v1/oauth/authorize",
        "https://www.dropbox.com/oauth2/authorize",
        "https://auth.atlassian.com/authorize",
        "https://account.box.com/api/oauth2/authorize",
        "https://discord.com/oauth2/authorize",
        "https://service.example.org/consent?client_id=test&redirect_uri=https%3A%2F%2Fmuse.ai%2Fcallback",
    )) {
        expect(ConnectorOAuth.isAuthorization(url), "Recognize authorization: " + java.net.URI(url).host)
        expect(ConnectorOAuth.externalAuthorization(url, source, false), "Route external")
        expect(ConnectorOAuth.externalAuthorization(url, source, true) == ConnectorOAuth.isGoogle(url), "Keep approved providers in original profile; only Google requires system browser")
    }
    val sameSite = "https://muse.ai/oauth/authorize?client_id=test&response_type=code"
    expect(!ConnectorOAuth.externalAuthorization(sameSite, source, true), "Same-origin allowed popup preserves opener")
    expect(ConnectorOAuth.isCallback("https://muse.ai/connectors/google/callback?code=fake&state=test"), "Callback")
    expect(ConnectorOAuth.isCallback("https://muse.ai/connectors/callback?error=access_denied&state=test"), "Cancellation callback")
    expect(!ConnectorOAuth.isAuthorization("https://service.example.org/oauth/callback?client_id=test&code=fake&state=test"), "Never treat callback as authorization request")
    expect(!ConnectorOAuth.isAuthorization("https://www.dropbox.com/file.pdf"), "Normal file remains a download")
    expect(!ConnectorOAuth.isGoogle("https://accounts.google.com.evil.example/"), "Reject lookalike Google host")
    expect(!ConnectorOAuth.isGoogle("https://accounts.google.com@evil.example/"), "Reject embedded userinfo")
    expect(ConnectorOAuth.httpsUrl("https://evil.example@accounts.google.com/") == null, "Reject any userinfo")
    expect(ConnectorOAuth.httpsUrl("https://accounts.google.com:8443/") == null, "Reject unexpected HTTPS port")
    expect(ConnectorOAuth.externalAuthorization("https://accounts.google.com:8443/", source, true), "Never embed Google host even at a disallowed port")
    expect(ConnectorOAuth.httpsUrl("http://accounts.google.com/") == null, "Reject insecure HTTP")
    expect(ConnectorOAuth.httpsUrl("intent://authorize") == null, "Reject custom scheme")
    expect(ConnectorOAuth.isLoginPage("https://cue.im/login?from=desktop"), "Preserve native account login")
    expect(!ConnectorOAuth.isLoginPage(source), "Connector settings are not native account login")

    expect(ConnectorOAuth.freshEntry("https://muse.ai/settings?state=secret#temporary") == "https://muse.ai/", "Restart without OAuth state, query or fragment")
    expect(ConnectorOAuth.freshEntry("https://muse.ai/connectors/callback?code=test&state=test") == null, "Never replay callback as entry")
    expect(ConnectorOAuth.freshEntry("https://accounts.google.com/o/oauth2/auth") == null, "Do not open Google entry")
    expect(ConnectorOAuth.freshEntry("http://muse.ai/") == null, "Reject insecure account entry")
    expect(ConnectorOAuth.freshEntry("https://user:pass@muse.ai/") == null, "No userinfo in external entry")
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
