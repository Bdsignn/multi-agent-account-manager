// Website icons are fetched by the manager, not by the account browser.
import { invoke } from "@tauri-apps/api/core";
import { parseSite } from "./sites";
const KEY = "mm-site-icons-v1";
const ttl = 7 * 86400000;
const pattern = /^data:image\/(?:png|jpeg|webp|gif|x-icon|svg\+xml);base64,[A-Za-z0-9+/=]+$/;
type Entry = { icon: string; time: number };
const cache = new Map<string, Entry>();
const pending = new Map<string, Promise<string | undefined>>();
const failed = new Map<string, number>();
try {
  const entries = JSON.parse(localStorage.getItem(KEY) || "[]") as [string,Entry][];
  for (const [key,entry] of entries) {
    if (entry && typeof entry.icon === "string" && entry.icon.length <= 220000 && pattern.test(entry.icon)
      && Date.now()-entry.time < ttl) cache.set(key,entry);
  }
} catch { /* cache is optional */ }
export function iconKey(url: string): string | undefined {
  const p = parseSite(url);
  if (!p || p.port || p.username || p.password) return;
  return p.origin;
}
export function cachedIcon(url: string): string | undefined {
  const key=iconKey(url);
  return key ? cache.get(key)?.icon : undefined;
}
function updateNodes(key: string, icon: string) {
  for (const node of document.querySelectorAll<HTMLElement>("[data-mm-site-icon]")) {
    if (node.dataset.mmSiteIcon !== key) continue;
    const img = new Image();
    img.alt = node.getAttribute("aria-label") || "";
    img.className = node.dataset.mmIconClass || "";
    img.draggable=false;
    img.onload = () => {
      if(node.isConnected && node.dataset.mmSiteIcon === key) {
        if(node.dataset.mmIconAvatar === "true") node.parentElement?.classList.add("has-photo");
        node.replaceWith(img);
      }
    };
    img.src = icon;
    // Keep the initial/letter if the website served invalid image content.
  }
}
export function discoverIcon(url: string): Promise<string | undefined> {
  const key = iconKey(url);
  if (!key) return Promise.resolve(undefined);
  const stored = cache.get(key);
  if (stored) return Promise.resolve(stored.icon);
  if (Date.now()-(failed.get(key) || 0) < 120000) return Promise.resolve(undefined);
  const active=pending.get(key);
  if (active) return active;
  const p = parseSite(url)!;
  p.search=""; p.hash="";
  const promise = invoke<string|null>("discover_site_icon", {url:p.href}).then(async icon=>{
    if (!icon || icon.length > 220000 || !pattern.test(icon)) throw new Error("No website icon");
    // Decode before persisting. A bogus ICO/SVG must never replace the initial.
    const img = new Image();
    await new Promise<void>((resolve,reject)=>{
      img.onload=()=>img.naturalWidth>0 && img.naturalHeight>0 ? resolve() : reject();
      img.onerror=reject;
      img.src=icon;
    });
    cache.set(key,{icon,time:Date.now()});
    while(cache.size>20) cache.delete(cache.keys().next().value!);
    try { localStorage.setItem(KEY,JSON.stringify(Array.from(cache))); } catch { /* in-memory cache still usable */ }
    updateNodes(key,icon);
    return icon;
  }).catch(()=>{failed.set(key,Date.now()); return undefined;}).finally(()=>pending.delete(key));
  pending.set(key,promise);
  return promise;
}
