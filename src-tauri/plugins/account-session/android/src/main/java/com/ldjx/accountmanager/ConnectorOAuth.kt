package com.ldjx.accountmanager

import java.net.URI
import java.net.URLDecoder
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

    private fun decode(raw: String): String? =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrNull()

    private fun fields(uri: URI): List<Pair<String, String>> = uri.rawQuery.orEmpty()
        .split('&').filter { it.isNotEmpty() }.mapNotNull {
            val key = decode(it.substringBefore('='))?.lowercase(Locale.ROOT) ?: return@mapNotNull null
            val value = decode(it.substringAfter('=', "")) ?: return@mapNotNull null
            key to value
        }

    private fun names(uri: URI): Set<String> = fields(uri).map { it.first }.toSet()

    // Only recognised official authorization domains may extend the *one popup* policy.
    // A group also lists legitimate sign-in/consent companion hosts. No broad wildcard
    // is added to the account allowlist and no native bridge is exposed on these pages.
    private val groups = listOf(
        setOf("github.com", "www.github.com"),
        setOf("slack.com", "app.slack.com", "www.slack.com"),
        setOf("notion.so", "www.notion.so", "api.notion.com", "notion.com", "www.notion.com"),
        setOf("dropbox.com", "www.dropbox.com"),
        setOf("auth.atlassian.com", "id.atlassian.com"),
        setOf("account.box.com", "app.box.com"),
        setOf("accounts.spotify.com"),
        setOf("discord.com", "www.discord.com"),
        setOf("linkedin.com", "www.linkedin.com"),
        setOf("gitlab.com"),
        setOf("bitbucket.org", "id.atlassian.com"),
        setOf("zoom.us", "www.zoom.us"),
        setOf("linear.app", "api.linear.app"),
        setOf("app.asana.com"),
        setOf("trello.com", "www.trello.com"),
        setOf("figma.com", "www.figma.com"),
        setOf("airtable.com", "www.airtable.com"),
        setOf("app.hubspot.com"),
        setOf("x.com", "twitter.com", "api.x.com", "api.twitter.com"),
    )
    private val browserHosts = setOf(
        "accounts.google.com", "login.microsoftonline.com", "login.microsoft.com",
        "login.live.com", "appleid.apple.com", "idmsa.apple.com", "salesforce.com",
        "okta.com", "auth0.com",
    )

    fun requiresSystemBrowser(raw: String?): Boolean {
        if (isGoogle(raw)) return true
        val host = httpsUrl(raw)?.host ?: return false
        return browserHosts.any { hostMatches(host, it) }
    }

    private fun groupFor(host: String?): Set<String>? {
        val h = host?.lowercase(Locale.ROOT) ?: return null
        return groups.firstOrNull { h in it } ?:
            groups.firstOrNull { "slack.com" in it && hostMatches(h, "slack.com") }?.plus(h)
            ?: groups.firstOrNull { "zoom.us" in it && hostMatches(h, "zoom.us") }?.plus(h)
    }

    fun isCallback(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        val queryNames = names(uri)
        val path = uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/')
        return queryNames.any { it in setOf("code", "access_token", "id_token", "refresh_token", "oauth_token", "aymh_complete") } ||
            ("state" in queryNames && "error" in queryNames) ||
            path.endsWith("/callback") || path.endsWith("/oauth/complete") ||
            path.endsWith("/oauth2/complete")
    }

    fun isAuthorization(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        if (isCallback(raw)) return false
        val queryNames = names(uri)
        val path = uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/')
        val authPath = path.endsWith("/authorize") || path.endsWith("/authorization") ||
            path.endsWith("/oauth/auth") || path.endsWith("/oauth2/auth")
        val githubInstall = uri.host.equals("github.com", true) &&
            Regex("^/apps/[a-z0-9-]+/installations/new$").matches(path)
        val oauthQuery = "client_id" in queryNames &&
            queryNames.any { it in setOf("redirect_uri", "response_type", "scope", "state", "code_challenge") }
        val githubLogin = uri.host.equals("github.com", true) && path == "/login" &&
            fields(uri).any { (name, value) ->
                name == "return_to" && (value.startsWith("/login/oauth/authorize?") ||
                    Regex("^/apps/[a-z0-9-]+/installations/new(?:\\?.*)?$").matches(value))
            }
        return oauthQuery || githubInstall || githubLogin ||
            (authPath && (groupFor(uri.host) != null || requiresSystemBrowser(raw))) ||
            (isGoogle(raw) && path.startsWith("/signin/oauth"))
    }

    fun hasAuthorizationParameters(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        return isCallback(raw) || names(uri).any { it in setOf("client_id", "state", "redirect_uri",
            "code_challenge", "response_type", "client_secret", "token", "access_token", "id_token") }
    }

    /** Only an initial OAuth navigation is passed to a real browser or scoped popup.
     * We never capture/replay a completion URL, modify state, share cookies, or read tokens.
     */
    fun safeAuthorization(raw: String?, isTrustedRedirect: (String) -> Boolean): Boolean {
        val uri = httpsUrl(raw) ?: return false
        if (!isAuthorization(raw) || uri.rawFragment != null || isCallback(raw)) return false
        val params = fields(uri)
        if (params.any { it.first in setOf("password", "client_secret", "access_token", "id_token", "refresh_token", "token", "code") }) return false
        val redirects = params.filter { it.first == "redirect_uri" }.map { it.second }
        if (redirects.size > 1) return false
        if (redirects.any { httpsUrl(it) == null || !isTrustedRedirect(it) }) return false
        // Unknown generic providers must identify an actual trusted callback.
        return groupFor(uri.host) != null || requiresSystemBrowser(raw) || redirects.size == 1
    }

    fun popupOrigins(raw: String?, isTrustedRedirect: (String) -> Boolean): Set<String>? {
        val uri = httpsUrl(raw) ?: return null
        if (requiresSystemBrowser(raw) || !safeAuthorization(raw, isTrustedRedirect)) return null
        return groupFor(uri.host)
    }

    /** Browser-owned connection: start at the administrator's real first-party page,
     * not at an OAuth URL generated in another cookie jar. Never export query/fragment
     * data, cross origins, or navigate to a callback. The user authorizes there.
     */
    fun browserOwnedPage(entry: String, source: String?): String? {
        val base = httpsUrl(entry) ?: return null
        if (isGoogle(entry) || isCallback(entry) || hasAuthorizationParameters(entry) ||
            base.rawQuery != null || base.rawFragment != null) return null
        val page = httpsUrl(source) ?: return base.toASCIIString()
        if (!page.host.equals(base.host, true) || isCallback(source) || isAuthorization(source) ||
            isLoginPage(source) || hasAuthorizationParameters(source) || page.rawQuery != null ||
            page.rawFragment != null) return base.toASCIIString()
        // Use only a normal same-origin navigation. Do not replay a handoff/link shim.
        return page.toASCIIString()
    }

    /** GitHub manual connector flows may open an official token settings page rather than
     * an OAuth authorize URL. Only this narrow path is eligible; no token value is read.
     */
    fun isGitHubTokenSettings(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        if (uri.host != "github.com" || uri.rawFragment != null || hasAuthorizationParameters(raw)) return false
        val path = uri.path.orEmpty().trimEnd('/')
        return path == "/settings/tokens" || path == "/settings/tokens/new" ||
            path == "/settings/personal-access-tokens" || path == "/settings/personal-access-tokens/new"
    }

    fun isLoginPage(raw: String?): Boolean {
        val path = httpsUrl(raw)?.path.orEmpty().lowercase(Locale.ROOT)
        return path.split('/').any { it in setOf("login", "signin", "sign-in", "sign_in", "register", "signup") }
    }

    // The built-in Muse account also allows Meta/CDN hosts. Only its own UI can
    // request an automatic refresh. Never refresh an OAuth transaction or login.
    fun isMusePage(providerId: String, raw: String?): Boolean {
        if (providerId != "muse") return false
        val uri = httpsUrl(raw) ?: return false
        if (uri.host.lowercase(Locale.ROOT) !in setOf("muse.ai", "www.muse.ai")) return false
        if (isLoginPage(raw) || isAuthorization(raw) || hasAuthorizationParameters(raw)) return false
        if (uri.path.orEmpty().lowercase(Locale.ROOT).split('/').any {
                it in setOf("auth", "oauth", "oauth2", "authorize", "callback", "logout", "sso")
            }) return false
        val fragment = uri.fragment.orEmpty()
        return fragment.isEmpty() || Regex("^/?[a-zA-Z0-9_/-]+$").matches(fragment)
    }

    // A Google account chooser is not itself an OAuth authorize URL. Its opaque
    // continue= parameters must stay in their original browser. Open only Muse.
    fun isGoogleChooser(raw: String?): Boolean {
        val uri = httpsUrl(raw) ?: return false
        if (!uri.host.equals("accounts.google.com", true) || uri.rawFragment != null || isCallback(raw)) return false
        return uri.path.orEmpty().lowercase(Locale.ROOT).trimEnd('/') in setOf(
            "/accountchooser", "/signin/chooser", "/signin/accountchooser",
            "/v2/accountchooser", "/v3/signin/accountchooser",
        )
    }

    // A POST may contain all OAuth fields in the body. It cannot be forwarded.
    // Recognize only the bare Google endpoint to restart on the Muse website.
    fun canRestartMuseGoogle(providerId: String, raw: String?, isTrustedRedirect: (String) -> Boolean): Boolean {
        if (providerId != "muse" || !isGoogle(raw)) return false
        val uri = httpsUrl(raw) ?: return false
        return safeAuthorization(raw, isTrustedRedirect) || isGoogleChooser(raw) ||
            (uri.host.equals("accounts.google.com", true) && uri.rawFragment == null && uri.rawQuery == null &&
                uri.rawPath in setOf("/o/oauth2/auth", "/o/oauth2/v2/auth"))
    }

    enum class AuthorizationRoute { AUTHORIZE, OPEN_MUSE, BLOCK }

    private val authorizationFields = setOf(
        "client_id", "response_type", "state", "scope", "redirect_uri", "access_type",
        "prompt", "include_granted_scopes", "code_challenge", "code_challenge_method",
        "nonce", "hl", "enable_granular_consent", "approval_prompt", "response_mode",
        "audience", "resource", "user_scope", "owner", "duration", "token_access_type",
    )

    // A normal browser navigation to the initial authorization endpoint is different
    // from forwarding an intermediate account chooser or replaying a callback.
    // Keep the original URI intact, including the provider's state and consent options.
    fun museAuthorizationRoute(
        source: String?, raw: String, initialGet: Boolean, isTrustedRedirect: (String) -> Boolean,
    ): AuthorizationRoute {
        val uri = httpsUrl(raw) ?: return AuthorizationRoute.BLOCK
        val google = isGoogle(raw)
        if (!google && uri.host.contains("accounts.google.com", ignoreCase = true)) return AuthorizationRoute.BLOCK
        val recognized = if (google) canRestartMuseGoogle("muse", raw, isTrustedRedirect)
            else safeAuthorization(raw, isTrustedRedirect)
        if (!recognized) return AuthorizationRoute.BLOCK
        if (!initialGet || !isMusePage("muse", source)) return AuthorizationRoute.OPEN_MUSE
        val endpoint = if (google) {
            uri.host.equals("accounts.google.com", true) &&
                uri.rawPath in setOf("/o/oauth2/auth", "/o/oauth2/v2/auth")
        } else {
            // Non-Google providers and custom OAuth relays must use an initial
            // authorization endpoint with an explicit Muse callback below.
            uri.rawPath.substringAfterLast('/') in setOf("authorize", "authorization", "oauth_authorize") ||
                (uri.host.equals("login.live.com", true) && uri.rawPath == "/oauth20_authorize.srf")
        }
        if (!endpoint || uri.rawQuery == null || uri.rawFragment != null) return AuthorizationRoute.OPEN_MUSE
        val pairs = fields(uri)
        val params = pairs.toMap()
        val rawFields = uri.rawQuery.split('&')
        val defaultCode = groupFor(uri.host) != null && "response_type" !in params
        if (pairs.size != params.size || pairs.size != rawFields.size ||
            rawFields.any { it.substringBefore('=') !in authorizationFields } ||
            (!defaultCode && params["response_type"] != "code") ||
            (google && params["scope"].isNullOrBlank()) ||
            listOf("client_id", "state", "redirect_uri").any { params[it].isNullOrBlank() }
        ) return AuthorizationRoute.OPEN_MUSE
        val callback = httpsUrl(params["redirect_uri"]) ?: return AuthorizationRoute.BLOCK
        // Use the provider's declared callback origins, never its broader media allowlist.
        if (callback.host.lowercase(Locale.ROOT) !in setOf("muse.ai", "www.muse.ai") ||
            callback.rawQuery != null || callback.rawFragment != null) return AuthorizationRoute.OPEN_MUSE
        return AuthorizationRoute.AUTHORIZE
    }

    fun museBrowserEntry(source: String?): String {
        // Only a known static settings path is portable between browser profiles.
        // In particular, never send a conversation/agent ID to a different profile.
        val path = httpsUrl(source)?.path?.trimEnd('/')
        return if (isMusePage("muse", source) && path in setOf("/settings", "/settings/connectors", "/connectors"))
            "https://muse.ai$path" else "https://muse.ai/"
    }

    fun browserCandidates(preferChrome: Boolean, defaultBrowser: String?, customTabs: String?, own: String): List<String> =
        listOfNotNull("com.android.chrome".takeIf { preferChrome }, defaultBrowser, customTabs)
            .filter { it.isNotBlank() && it != own && it != "android" }.distinct()
}

/** An OAuth grant permits only its official authorization service inside
 * the existing one-time popup. It is never inherited by another popup/account.
 */
internal class ConnectorPopupScope {
    private var origins: Set<String> = emptySet()
    fun isActive(): Boolean = origins.isNotEmpty()
    fun clear() { origins = emptySet() }
    fun allows(raw: String?): Boolean {
        val uri = ConnectorOAuth.httpsUrl(raw) ?: return false
        return !ConnectorOAuth.requiresSystemBrowser(raw) && uri.host.lowercase(Locale.ROOT) in origins
    }
    fun start(raw: String?, trustedSource: Boolean, isTrustedRedirect: (String) -> Boolean): Boolean {
        if (!trustedSource || isActive()) return false
        val next = ConnectorOAuth.popupOrigins(raw, isTrustedRedirect) ?: return false
        origins = next
        return true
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

/** A visit to Chrome started outside the app has no Android launch result. Record
 * just one opportunity to revalidate a visible connector, scoped to the same page.
 * It never blocks input or grants permission to display a connected status. */
internal class MuseForegroundCheck {
    companion object {
        // Returns a boolean only. Do not inspect Google, read account data,
        // simulate user input or interact with the Connect button.
        const val PAGE_GUARD = """
            (function(explicit) {
              try {
                if (window !== window.top || !['https://muse.ai','https://www.muse.ai'].includes(location.origin) ||
                    document.readyState !== 'complete' || document.visibilityState !== 'visible' || !navigator.onLine) return false;
                const visible = el => el.getClientRects().length && getComputedStyle(el).visibility === 'visible';
                if (Array.from(document.querySelectorAll('input[type="password"], input[type="email"]')).some(el => visible(el) || el.value.length) ||
                    document.querySelector('[data-streaming="true"]') ||
                    Array.from(document.querySelectorAll('[aria-busy="true"], [role="progressbar"]')).some(visible)) return false;
                if (Array.from(document.querySelectorAll('audio,video')).some(m => !m.paused)) return false;
                for (const field of document.querySelectorAll('textarea,input:not([type]),input[type="text"],input[type="search"],input[type="file"],[contenteditable]:not([contenteditable="false"])')) {
                  if (field.matches('input[type="file"]') && field.files.length ||
                      field.isContentEditable && (field.textContent.trim().length || field.querySelector('img,video,audio')) ||
                      !field.isContentEditable && field.value && field.value.length) return false;
                }
                if (explicit || /(?:^|\/)(connectors?|integrations?)(?:\/|$)/i.test(location.pathname + '/' + location.hash.slice(1))) return true;
                // Settings may be a modal over the chat rather than a new URL.
                for (const el of document.querySelectorAll('button,[role="button"],[role="tab"],h1,h2,h3,[role="heading"]')) {
                  const label = (el.getAttribute('aria-label') || el.textContent || '').trim();
                  if (/^(connect(ors?|ed)?|disconnect|google drive|hubungkan|terhubung|konektor|连接|连接器|已连接)$/i.test(label) && visible(el)) return true;
                }
                return false;
              } catch (_) { return false; }
            })
        """
    }

    private var pending: Pair<Long, String>? = null

    fun arm(generation: Long, providerId: String, page: String?) {
        pending = if (page != null && ConnectorOAuth.isMusePage(providerId, page)) generation to page else null
    }

    fun clear() { pending = null }

    fun take(generation: Long, page: String?): Boolean {
        val previous = pending ?: return false
        clear()
        return previous.first == generation && previous.second == page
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
