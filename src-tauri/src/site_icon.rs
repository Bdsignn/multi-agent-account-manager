// Discover public website favicons without account cookies or third-party favicon services.
use base64::{engine::general_purpose::STANDARD, Engine};
use regex::Regex;
use std::{net::{IpAddr, SocketAddr}, sync::LazyLock, time::Duration};
use tauri::Webview;
use url::Url;

const HTML_MAX: usize = 512 * 1024;
const ICON_MAX: usize = 160 * 1024;
static LINKS: LazyLock<Regex> = LazyLock::new(|| Regex::new(r#"(?is)<!--.*?-->|<script\b[^>]*>.*?</script\s*>|<link\b(?:[^>"']|"[^"]*"|'[^']*')*>"#).unwrap());
static ATTRS: LazyLock<Regex> = LazyLock::new(|| Regex::new(r#"(?is)\b([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))"#).unwrap());

fn public_ip(addr: IpAddr) -> bool {
    match addr {
        IpAddr::V4(a) => {
            let [x,y,z,_] = a.octets();
            !a.is_private() && !a.is_loopback() && !a.is_link_local() && !a.is_multicast()
                && !a.is_unspecified() && !a.is_documentation()
                && x != 0 && x < 224 && !(x == 100 && (64..=127).contains(&y))
                && !(x == 192 && y == 0 && z <= 2) && !(x == 198 && (y == 18 || y == 19))
        }
        IpAddr::V6(a) => {
            if let Some(v4) = a.to_ipv4_mapped() { return public_ip(IpAddr::V4(v4)); }
            // Public global unicast only; no transition, local, link-local or documentation ranges.
            let s=a.segments();
            (s[0] & 0xe000) == 0x2000 && s[0] != 0x2002 && !(s[0] == 0x2001 && s[1] <= 0x0db8)
        }
    }
}
fn safe_url(u: &Url) -> bool {
    u.scheme() == "https" && u.username().is_empty() && u.password().is_none()
        && u.port_or_known_default() == Some(443)
        && matches!(u.host(), Some(url::Host::Domain(d)) if d.contains('.') && !d.ends_with(".localhost") && !d.ends_with(".local") && !d.ends_with(".internal"))
}
async fn fetch(mut url: Url, limit: usize) -> Option<(Url, Vec<u8>, String)> {
    for _ in 0..=3 {
        if !safe_url(&url) { return None; }
        let host = url.host_str()?.to_owned();
        let addresses: Vec<SocketAddr> = tokio::net::lookup_host((host.as_str(), 443)).await.ok()?.collect();
        if addresses.is_empty() || addresses.iter().any(|a| !public_ip(a.ip())) { return None; }
        let client = crate::platform::new_reqwest_client_builder()
            .no_proxy().redirect(reqwest::redirect::Policy::none())
            .resolve_to_addrs(&host, &addresses).timeout(Duration::from_secs(5))
            .user_agent("Multi-Muse/0.9.7 (favicon discovery)").build().ok()?;
        let mut response = client.get(url.clone()).send().await.ok()?;
        if response.status().is_redirection() {
            url = url.join(response.headers().get(reqwest::header::LOCATION)?.to_str().ok()?).ok()?;
            url.set_fragment(None);
            continue;
        }
        if !response.status().is_success() || response.content_length().is_some_and(|n| n > limit as u64) { return None; }
        let mime = response.headers().get(reqwest::header::CONTENT_TYPE).and_then(|v| v.to_str().ok()).unwrap_or("").to_ascii_lowercase();
        let mut bytes = Vec::new();
        while let Some(chunk) = response.chunk().await.ok()? {
            if bytes.len() + chunk.len() > limit { return None; }
            bytes.extend_from_slice(&chunk);
        }
        return Some((url, bytes, mime));
    }
    None
}
fn icons(page: &Url, html: &str) -> Vec<Url> {
    let mut hits = Vec::new();
    for tag in LINKS.find_iter(html).take(100) {
        if !tag.as_str().get(..5).is_some_and(|s| s.eq_ignore_ascii_case("<link")) { continue; }
        let mut rel = String::new(); let mut href = String::new();
        for a in ATTRS.captures_iter(tag.as_str()) {
            let value = (2..=4).find_map(|i| a.get(i)).map(|m| m.as_str()).unwrap_or("");
            match a[1].to_ascii_lowercase().as_str() {
                "rel" => rel = value.to_ascii_lowercase(),
                "href" => href = value.replace("&amp;", "&"),
                _ => {}
            }
        }
        let score = if rel.split_ascii_whitespace().any(|r| r=="apple-touch-icon" || r=="apple-touch-icon-precomposed") { 0 }
            else if rel.split_ascii_whitespace().any(|r| r=="icon" || r=="mask-icon") { 1 } else { continue };
        if !href.is_empty() {
            if let Ok(mut u) = page.join(&href) {
                u.set_fragment(None);
                if safe_url(&u) { hits.push((score,u)); }
            }
        }
    }
    hits.sort_by_key(|(score,_)| *score);
    let mut result = Vec::new();
    for (_,u) in hits { if !result.contains(&u) { result.push(u); } }
    if let Ok(u) = page.join("/favicon.ico") { if !result.contains(&u) { result.insert(0,u); } }
    // Prefer explicit links, preserve root ICO as fallback even if many links.
    if result.len() > 1 && result[0].path() == "/favicon.ico" {
        let fallback=result.remove(0); result.truncate(4); result.push(fallback);
    }
    result
}
fn manifest_link(page: &Url, html: &str) -> Option<Url> {
    for tag in LINKS.find_iter(html).take(100) {
        if !tag.as_str().get(..5).is_some_and(|s| s.eq_ignore_ascii_case("<link")) { continue; }
        let mut rel = String::new();
        let mut href = String::new();
        for a in ATTRS.captures_iter(tag.as_str()) {
            let value = (2..=4).find_map(|i| a.get(i)).map(|m| m.as_str()).unwrap_or("");
            match a[1].to_ascii_lowercase().as_str() {
                "rel" => rel = value.to_ascii_lowercase(),
                "href" => href = value.replace("&amp;", "&"),
                _ => {}
            }
        }
        if rel.split_ascii_whitespace().any(|r| r=="manifest") {
            if let Ok(mut u)=page.join(&href) {
                u.set_fragment(None);
                if !href.is_empty() && safe_url(&u) { return Some(u); }
            }
        }
    }
    None
}
fn manifest_icons(page: &Url, bytes: &[u8]) -> Vec<Url> {
    let Ok(value)=serde_json::from_slice::<serde_json::Value>(bytes) else { return Vec::new(); };
    let Some(items)=value.get("icons").and_then(|v| v.as_array()) else { return Vec::new(); };
    let mut icons=Vec::new();
    for item in items.iter().take(32) {
        if let Some(src)=item.get("src").and_then(|v| v.as_str()) {
            if let Ok(mut url)=page.join(src) {
                url.set_fragment(None);
                if safe_url(&url) && !icons.contains(&url) { icons.push(url); }
            }
        }
    }
    icons.truncate(3);
    icons
}
fn image_mime(bytes: &[u8], mime: &str) -> Option<&'static str> {
    if bytes.starts_with(b"\x89PNG\r\n\x1a\n") { return Some("image/png"); }
    if bytes.starts_with(&[0,0,1,0]) { return Some("image/x-icon"); }
    if bytes.starts_with(&[0xff,0xd8,0xff]) { return Some("image/jpeg"); }
    if bytes.starts_with(b"RIFF") && bytes.get(8..12)==Some(b"WEBP") { return Some("image/webp"); }
    if bytes.starts_with(b"GIF87a") || bytes.starts_with(b"GIF89a") { return Some("image/gif"); }
    // SVG is displayed only as an <img> data URI (not an inline document).
    if mime.starts_with("image/svg+xml") {
        let s=std::str::from_utf8(bytes).ok()?.to_ascii_lowercase();
        if s.contains("<svg") && !["<!doctype","<!entity","<script","<foreignobject","javascript:"].iter().any(|t| s.contains(t)) {
            return Some("image/svg+xml");
        }
    }
    None
}
async fn discover(mut page: Url) -> Option<String> {
    if !safe_url(&page) { return None; }
    page.set_query(None);
    page.set_fragment(None);
    let (candidates, manifest) = match fetch(page.clone(), HTML_MAX).await {
        Some((final_url,html,_)) => {
            let html=String::from_utf8_lossy(&html);
            (icons(&final_url, &html), manifest_link(&final_url,&html))
        }
        None => (vec![page.join("/favicon.ico").ok()?], None),
    };
    async fn fetch_icons(candidates: Vec<Url>) -> Option<String> {
        for candidate in candidates {
            if let Some((_,bytes,mime)) = fetch(candidate,ICON_MAX).await {
                if let Some(kind) = image_mime(&bytes,&mime) {
                    return Some(format!("data:{kind};base64,{}",STANDARD.encode(&bytes)));
                }
            }
        }
        None
    }
    if let Some(icon)=fetch_icons(candidates).await { return Some(icon); }
    if let Some(url)=manifest {
        if let Some((url,bytes,_))=fetch(url,64*1024).await {
            return fetch_icons(manifest_icons(&url,&bytes)).await;
        }
    }
    None
}
#[tauri::command]
pub(crate) async fn discover_site_icon(webview: Webview, url: String) -> Result<Option<String>, String> {
    if webview.label() != "manager" { return Err("Manager only".into()); }
    let page=Url::parse(&url).map_err(|_| "Invalid website")?;
    Ok(tokio::time::timeout(Duration::from_secs(18),discover(page)).await.ok().flatten())
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn public_only() {
        for s in ["127.0.0.1","10.1.2.3","169.254.169.254","100.64.0.1","::1","fc00::1","::ffff:127.0.0.1","192.168.1.1"] {
            assert!(!public_ip(s.parse().unwrap()),"{s}");
        }
        assert!(public_ip("8.8.8.8".parse().unwrap()));
        assert!(!safe_url(&Url::parse("https://user:secret@example.org/").unwrap()));
        assert!(!safe_url(&Url::parse("https://127.0.0.1/").unwrap()));
    }
    #[test] fn picks_website_icons() {
        let page=Url::parse("https://example.org/app/").unwrap();
        let list=icons(&page,r#"<link href="/other.svg" rel="stylesheet"><link rel="shortcut icon" href="assets/ai.svg"><link rel='apple-touch-icon' href='https://cdn.example.org/ai.png'><!--<link rel="icon" href="/hidden">-->"#);
        assert_eq!(list.iter().map(Url::as_str).collect::<Vec<_>>(),vec!["https://cdn.example.org/ai.png","https://example.org/app/assets/ai.svg","https://example.org/favicon.ico"]);
        assert!(image_mime(b"<html>Not an image</html>","text/html").is_none());
    }
    #[test] fn manifest_fallback_is_public_only() {
        let page=Url::parse("https://example.org/app/").unwrap();
        let manifest=manifest_link(&page,r#"<link rel="manifest" href="/app/site.webmanifest">"#).unwrap();
        assert_eq!(manifest.as_str(),"https://example.org/app/site.webmanifest");
        let urls=manifest_icons(&manifest,br#"{"icons":[{"src":"logo.png"},{"src":"http://insecure.example/icon.png"},{"src":"https://127.0.0.1/icon.png"}]}"#);
        assert_eq!(urls.iter().map(Url::as_str).collect::<Vec<_>>(),vec!["https://example.org/app/logo.png"]);
    }
}
