// Multi Muse • mounted only when the browser location panel is open.
import { invoke } from "@tauri-apps/api/core";
import { escapeHtml, getLanguage } from "../i18n";
import regions from "./regions.json";

type Point = {country:string; latitude:number; longitude:number};
const words = {
  id: ["Cari negara atau wilayah", "Aktifkan lokasi", "Gunakan lokasi perangkat", "Nonaktif", "Aktif", "tab", "Lokasi berlaku untuk semua tab akun sampai aplikasi ditutup. Izinkan akses lokasi di situs yang memerlukannya. Alamat IP tetap sama.", "Negara tidak ditemukan", "Gagal mengubah lokasi", "Pilih lokasi", "Memuat…"],
  en: ["Find a country or territory", "Enable location", "Use device location", "Off", "Active", "tabs", "Applies to all account tabs until you quit. Allow location access on sites that require it. Your IP address stays the same.", "No matching locations", "Could not change location", "Choose location", "Loading…"],
  zh: ["查找国家或地区","启用位置","使用设备位置","未启用","已启用","个标签页","适用于所有账号页面，退出应用后重置。请允许网站访问位置。IP 地址保持不变。","未找到位置","无法更改位置","选择位置","加载中…"]
};
let lastChoice = "ID";
class BrowserLocation extends HTMLElement {
  async connectedCallback() {
    const language = getLanguage();
    const key = language === "zh-CN" ? "zh" : language;
    const w = words[key].slice();
    if (document.documentElement.dataset.platform === "android") {
      w[2] = {id:"Nonaktifkan lokasi",en:"Disable location",zh:"关闭位置"}[key];
      w[6] = {
        id:"Simulasi untuk halaman HTTPS di browser akun. Beri izin saat situs meminta lokasi. GPS ponsel dan IP tetap sama. Pilihan disimpan hingga dinonaktifkan; tidak berlaku pada Chrome atau browser eksternal.",
        en:"Simulates a position in HTTPS account pages. Allow each site when prompted. The device GPS and IP stay unchanged. Saved until disabled; does not affect Chrome or external browsers.",
        zh:"仅模拟账号浏览器 HTTPS 网页的位置，网站需经确认。设备 GPS 和 IP 不变。设置保留至关闭，不影响外部浏览器。"
      }[key];
    }
    const places = regions.slice().sort((a,b) => a[key].localeCompare(b[key],language));
    this.textContent = w[10];
    let current: Point | null;
    try { current = await invoke<Point|null>("browser_location"); }
    catch (error) { this.textContent = String(error); return; }
    if (!this.isConnected) return;
    let selected = places.find(p => p.code === (current?.country ?? lastChoice)) ?? places[0];
    let busy = false;
    this.innerHTML = `
      <div class="mm-filters">
        <input type="search" class="modal-input" aria-label="${w[0]}" placeholder="${w[0]}" />
        <select class="modal-input" aria-label="${w[9]}"></select>
      </div>
      <svg class="mm-world" viewBox="0 0 720 360" role="img" aria-label="${w[9]}">
        <g>${places.map(p=>`<path data-region="${p.code}" d="${p.d || 'M'+(360+p.lon*2)+' '+(180-p.lat*2)+'h2v2h-2z'}"><title>${escapeHtml(p[key])}</title></path>`).join("")}</g>
        <circle r="5" fill="#2563eb" stroke="white" stroke-width="2" pointer-events="none"/>
      </svg>
      <div class="mm-state"><div><b></b><small></small></div>
        <button class="btn" type="button"></button></div>
      <div class="mm-feedback" aria-live="polite"></div>
      <div class="modal-desc">${w[6]}</div>`;
    const search = this.querySelector('input')!;
    const list = this.querySelector('select')!;
    const toggle = this.querySelector('button')!;
    const dot = this.querySelector('circle')!;
    const status = this.querySelector('.mm-feedback')!;
    function filter() {
      const term = search.value.trim().toLowerCase();
      const options = places.filter(p=>[p.code,p.id,p.en,p.zh].some(s=>s.toLowerCase().includes(term)));
      list.replaceChildren(...options.map(p => new Option(p[key] + ' · ' + p.code, p.code)));
      if (!options.length) list.add(new Option(w[7],""));
      list.disabled = !options.length;
      if (options.some(p=>p.code === selected.code)) list.value = selected.code;
      else if (options.length) {
        list.add(new Option(w[9],""), 0);
        list.value = "";
      }
      toggle.disabled = !current && !list.value;
    }
    const draw = () => {
      lastChoice = selected.code;
      this.querySelector('.chosen')?.classList.remove('chosen');
      this.querySelector('[data-region="'+selected.code+'"]')?.classList.add('chosen');
      dot.setAttribute('cx', String(360 + selected.lon * 2));
      dot.setAttribute('cy', String(180 - selected.lat * 2));
      this.querySelector('b')!.textContent = selected[key] + ' · ' + (current ? w[4] : w[3]);
      this.querySelector('small')!.textContent = selected.lat.toFixed(4) + '°, ' + selected.lon.toFixed(4) + '°';
      toggle.classList.toggle('primary',!current);
      toggle.textContent = current ? w[2] : w[1];
      filter();
    };
    const change = async (next: typeof selected, enable:boolean) => {
      if (busy) return;
      busy = true;
      search.disabled = list.disabled = toggle.disabled = true;
      status.textContent = w[10];
      const location = enable ? {country:next.code, latitude:next.lat, longitude:next.lon} : null;
      try {
        const count = await invoke<number>('set_browser_location',{location});
        current = location;
        selected = next;
        status.textContent = (current ? w[4] : w[3]) + ' · ' + count + ' ' + w[5];
      } catch (error) {
        status.textContent = w[8] + ' · ' + String(error);
      } finally {
        busy = false;
        search.disabled = false;
        search.value = "";
        draw();
      }
    };
    const pick = (code?:string) => {
      const next = places.find(p=>p.code===code);
      if (busy || !next) return;
      search.value = "";
      if (current) void change(next,true);
      else { selected=next; status.textContent=""; draw(); }
    };
    toggle.onclick = () => void change(selected,!current);
    list.onchange = () => pick(list.value);
    search.oninput = filter;
    search.onkeydown = event => {
      if (event.key === "Enter" && !event.isComposing) {
        event.preventDefault();
        pick(Array.from(list.options).find(o=>o.value)?.value);
      }
    };
    this.querySelector("svg")!.addEventListener('click',event=>{
      if (event.target instanceof Element) pick(event.target.closest('path')?.dataset.region);
    });
    draw();
  }
}
if (!customElements.get("mm-location")) customElements.define("mm-location",BrowserLocation);
