package com.ldjx.accountmanager

import java.net.URI
import java.util.Locale

/** Routing only. Never reads, copies or exchanges authorization codes, cookies or tokens. */
internal object ConnectorOAuth {
    fun httpsUrl(raw: String?): URI? {
        if (raw.isNullOrBlank()) return null
        return runCatching { URI(raw) }.getOrNull()?.takeIf {
            it.scheme.equals("https", true) && !it.host.isNullOrBlank() &&
                it.rawUserInfo == null && (it.port == -1 || it.port == 443)
        }
    }

    // Start a fresh transaction in the browser. Never hand off WebView-generated state,
    // PKCE data, query parameters, fragments or one-use callback URLs.
    fun freshEntry(raw: String?): String? {
        val uri = httpsUrl(raw) ?: return null
        if (isAuthorization(raw) || isCallback(raw)) return null
        return URI("https", null, uri.host, -1, "/", null, null).toASCIIString()
    }

    fun hostMatches(host: String?, domain: String): Boolean {
        val clean = host?.lowercase(Locale.ROOT) ?: return false
        val base = domain.lowercase(Locale.ROOT)
        return clean == base || clean.endsWith(".$base")
    }

    // Detect the host even when its URL has a disallowed port or userinfo. Opening it still
    // requires httpsUrl() to succeed; malformed variants must not fall through into a WebView.
    fun isGoogle(raw: String?): Boolean = hostMatches(
        raw?.let { runCatching { URI(it).host }.getOrNull() }, "accounts.google.com",
    )

    private fun names(uri: URI): Set<String> = uri.rawQuery.orEmpty().split('&')
        .map { it.substringBefore('=').lowercase(Locale.ROOT) }.toSet()

    private val authorizationHosts = setOf(
        "login.microsoftonline.com", "login.microsoft.com", "login.live.com",
        "github.com", "slack.com", "dropbox.com", "notion.so", "notion.com",
        "auth.atlassian.com", "account.box.com", "accounts.spotify.com", "discord.com",
        "linkedin.com", "salesforce.com", "zoom.us", "okta.com", "auth0.com",
        "gitlab.com", "bitbucket.org", "x.com", "twitter.com", "appleid.apple.com",
    )

    /** A generic OAuth authorization request, including custom providers; not a callback. */
    fun isAuthorization(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        if (isGoogle(raw)) return true
        val fields = names(uri)
        if (isCallback(raw)) return false
        val path = uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/')
        val authPath = path.endsWith("/authorize") || path.endsWith("/authorization") ||
            path.endsWith("/oauth/authorize") || path.endsWith("/oauth2/authorize") ||
            path.endsWith("/oauth/auth") || path.endsWith("/oauth2/auth") ||
            path.endsWith("/oauth2/v2.0/authorize")
        val oauthQuery = "client_id" in fields &&
            fields.any { it in setOf("redirect_uri", "response_type", "scope", "state", "code_challenge") }
        return oauthQuery || (authPath && authorizationHosts.any { hostMatches(uri.host, it) })
    }

    fun isCallback(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        val fields = names(uri)
        val path = uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/')
        return ("state" in fields && fields.any { it == "code" || it == "error" }) ||
            path.endsWith("/callback") || path.endsWith("/oauth/complete") ||
            path.endsWith("/oauth2/complete")
    }

    fun isLoginPage(raw: String?): Boolean {
        val path = httpsUrl(raw)?.path.orEmpty().lowercase(Locale.ROOT)
        return path.split('/').any { it in setOf("login", "signin", "sign-in", "sign_in", "register", "signup") }
    }

    fun externalAuthorization(raw: String?, source: String?, isAllowed: Boolean): Boolean {
        if (isGoogle(raw)) return true
        if (!isAuthorization(raw)) return false
        // Match upstream: approved provider hosts stay in the isolated account profile,
        // retaining cookies, popup opener and callback. Google is the policy exception above.
        return !isAllowed
    }
}

/** One pending browser visit, bound to the exact view generation, never proof of consent. */
internal class ConnectorReturnState {
    private data class Pending(val generation: Long, val source: String, val started: Long, var paused: Boolean = false)
    private var pending: Pending? = null

    fun begin(generation: Long, source: String, now: Long) {
        pending = Pending(generation, source, now)
    }

    fun markPaused() { pending?.paused = true }
    fun clear() { pending = null }
    fun isPending() = pending != null

    fun consume(generation: Long, now: Long): String? {
        val visit = pending ?: return null
        if (visit.generation != generation || now < visit.started || now - visit.started > 10 * 60 * 1000L) {
            clear()
            return null
        }
        if (!visit.paused) return null
        clear()
        return visit.source
    }
}

/** One async popup for a recent actual tap in the verified current main view.
 * Activity clears the grant on every top-level navigation/account switch.
 * The trusted source and one-window checks also apply to native gesture popups.
 */
internal class ConnectorPopupActivation {
    private var tapAt: Long? = null
    fun recordTap(now: Long) { tapAt = now }
    fun clear() { tapAt = null }
    fun consume(nativeGesture: Boolean, now: Long): Boolean {
        val tap = tapAt
        clear()
        return nativeGesture || (tap != null && now >= tap && now - tap <= 12000L)
    }
}
