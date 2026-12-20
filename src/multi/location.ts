// Multi Muse: one explicit location setting for all internal account browser pages.
import { invoke } from "@tauri-apps/api/core";
import { escapeHtml, getLanguage } from "../i18n";
import regions from "./regions.json";
type Point = {country:string; address:string; latitude:number; longitude:number};
const copy = {
 id: {region:"Negara/wilayah", address:"Cari alamat, kota, kode pos, atau tempat", search:"Cari alamat", coordinates:"Koordinat (lintang, bujur)", apply:"Terapkan lokasi", off:"Nonaktifkan", active:"Lokasi aktif", inactive:"Lokasi nonaktif", loading:"Memuat…", none:"Alamat tidak ditemukan. Coba alamat lain atau masukkan koordinat.", failed:"Tidak dapat mengubah lokasi", hint:"250 negara/wilayah tersedia offline. Pencarian alamat menggunakan layanan geocoder Android dan memerlukan internet. Data alamat hanya dikirim saat menekan Cari alamat.", scope:"Lokasi simulasi berlaku otomatis pada browser HTTPS di Multi Muse setelah situs diberi izin. GPS, IP, Chrome dan aplikasi lain tidak berubah.", choose:"Pilih hasil pencarian", invalid:"Koordinat harus valid: lintang -90–90 dan bujur -180–180.", tabs:"browser diperbarui", manual:"Koordinat manual", pending:"Lokasi siap disimpan; berlaku pada browser yang dibuka berikutnya."},
 en: {region:"Country / territory", address:"Search address, city, postcode or place", search:"Find address", coordinates:"Coordinates (latitude, longitude)", apply:"Apply location", off:"Disable", active:"Location active", inactive:"Location off", loading:"Loading…", none:"No address found. Try another address or enter coordinates.", failed:"Could not change location", hint:"250 countries/territories available offline. Address search uses Android geocoding and requires internet. The search is sent only when you press Find address.", scope:"Simulated location automatically applies to HTTPS pages inside Multi Muse after site consent. GPS, IP, Chrome and other apps stay unchanged.", choose:"Choose an address", invalid:"Use valid coordinates: latitude -90–90, longitude -180–180.", tabs:"browser views updated", manual:"Manual coordinates", pending:"Location saved; applies to newly opened browser views."},
 zh: {region:"国家或地区", address:"搜索地址、城市、邮编或地点", search:"搜索地址", coordinates:"坐标（纬度，经度）", apply:"应用位置", off:"关闭", active:"位置已启用", inactive:"位置未启用", loading:"加载中…", none:"未找到地址，请尝试其他地址或手动输入坐标。", failed:"无法更改位置", hint:"离线支持250个国家和地区。地址搜索使用 Android 地理编码，需要网络；仅在点击搜索时发送地址。", scope:"经网站授权后，模拟位置自动用于 Multi Muse 内部 HTTPS 页面。设备 GPS、IP、Chrome 和其他应用保持不变。", choose:"选择搜索结果", invalid:"请输入有效坐标：纬度 -90–90，经度 -180–180。", tabs:"浏览器已更新", manual:"手动坐标", pending:"位置已保存，下次打开浏览器时生效。"}
};
function validPoint(latitude:number,longitude:number) {
 return Number.isFinite(latitude) && Number.isFinite(longitude) && Math.abs(latitude)<=90 && Math.abs(longitude)<=180;
}
class BrowserLocation extends HTMLElement {
 async connectedCallback() {
  const lang=getLanguage(), key=lang==="zh-CN"?"zh":lang, w=copy[key];
  const android=document.documentElement.dataset.platform==="android";
  const places=regions.slice().sort((a,b)=>a[key].localeCompare(b[key],lang));
  this.textContent=w.loading;
  let current:Point|null;
  try { current=await invoke<Point|null>("browser_location"); } catch(e){this.textContent=String(e);return;}
  if(!this.isConnected)return;
  const initial=places.find(p=>p.code==="ID")??places[0];
  let draft:Point=current??{country:initial.code,address:initial[key],latitude:initial.lat,longitude:initial.lon};
  let busy=false, searching=false;
  let results:Point[]=[];
  this.innerHTML=`
    <div class="mm-location-fields">
      <label>${w.region}<select class="modal-input mm-region" aria-label="${w.region}"></select></label>
      ${android?`<form class="mm-address-search"><label>${w.address}<input class="modal-input" type="search" maxlength="200" placeholder="${w.address}" required minlength="3"></label><button type="submit" class="btn">${w.search}</button></form><select class="modal-input mm-address-results" hidden aria-label="${w.choose}"></select>`:""}
      <label>${w.coordinates}<div class="mm-filters"><input class="modal-input mm-lat" type="number" inputmode="decimal" step="any" min="-90" max="90" aria-label="Latitude"><input class="modal-input mm-lon" type="number" inputmode="decimal" step="any" min="-180" max="180" aria-label="Longitude"></div></label>
    </div>
    <svg class="mm-world" viewBox="0 0 720 360" role="img" aria-label="${w.region}">
      <g>${places.map(p=>`<path data-region="${p.code}" d="${p.d || 'M'+(360+p.lon*2)+' '+(180-p.lat*2)+'h2v2h-2z'}"><title>${escapeHtml(p[key])}</title></path>`).join("")}</g>
      <circle r="5" fill="#2563eb" stroke="white" stroke-width="2" pointer-events="none"/>
    </svg>
    <div class="mm-state"><div><b></b><small></small></div><div class="mm-location-actions"><button class="btn primary mm-apply" type="button">${w.apply}</button><button class="btn mm-off" type="button">${w.off}</button></div></div>
    <div class="mm-feedback" aria-live="polite"></div>
    <div class="modal-desc">${escapeHtml(android?w.hint:"")} ${escapeHtml(w.scope)}</div>`;
  const region=this.querySelector<HTMLSelectElement>(".mm-region")!;
  const lat=this.querySelector<HTMLInputElement>(".mm-lat")!, lon=this.querySelector<HTMLInputElement>(".mm-lon")!;
  const apply=this.querySelector<HTMLButtonElement>(".mm-apply")!, off=this.querySelector<HTMLButtonElement>(".mm-off")!;
  const status=this.querySelector<HTMLElement>(".mm-feedback")!, resultSelect=this.querySelector<HTMLSelectElement>(".mm-address-results");
  const dot=this.querySelector("circle")!;
  region.replaceChildren(new Option(w.manual,"ZZ"),...places.map(p=>new Option(p[key]+" · "+p.code,p.code)));
  const sync=()=>{
   region.value=places.some(p=>p.code===draft.country)?draft.country:"ZZ";
   lat.value=String(draft.latitude);lon.value=String(draft.longitude);
   this.querySelector(".chosen")?.classList.remove("chosen");
   this.querySelector('[data-region="'+region.value+'"]')?.classList.add("chosen");
   dot.setAttribute("cx",String(360+draft.longitude*2));dot.setAttribute("cy",String(180-draft.latitude*2));
   this.querySelector("b")!.textContent=(current?w.active:w.inactive)+(current?" · "+(current.address||current.country):"");
   this.querySelector("small")!.textContent=(current?current.latitude.toFixed(6)+", "+current.longitude.toFixed(6):draft.address);
   off.disabled=busy||!current;
   apply.disabled=busy;
  };
  const setBusy=(value:boolean)=>{
   busy=value;
   for(const control of this.querySelectorAll<HTMLInputElement|HTMLSelectElement|HTMLButtonElement>("input, select, button"))control.disabled=value;
   sync();
  };
  const change=async(point:Point|null)=>{
   if(busy)return;
   if(point&&!validPoint(point.latitude,point.longitude)){status.textContent=w.invalid;return;}
   setBusy(true);status.textContent=w.loading;
   try{
    const count=await invoke<number>("set_browser_location",{location:point});
    current=point;
    if(point)draft=point;
    status.textContent=point?(count?count+" "+w.tabs:w.pending):w.inactive;
   }catch(e){status.textContent=w.failed+" · "+String(e);}
   finally{setBusy(false);}
  };
  const pick=(point:Point)=>{
   if(busy)return;
   draft=point;sync();
   if(current)void change(point);
  };
  const pickRegion=(code:string)=>{
   const p=places.find(p=>p.code===code);
   if(p)pick({country:p.code,address:p[key],latitude:p.lat,longitude:p.lon});
  };
  region.onchange=()=>pickRegion(region.value);
  this.querySelector("svg")!.addEventListener("click",ev=>{
   if(ev.target instanceof Element){const p=ev.target.closest("path")?.getAttribute("data-region");if(p)pickRegion(p);}
  });
  function clearAddress(){draft={...draft,country:"ZZ",address:w.manual};region.value="ZZ";if(resultSelect)resultSelect.hidden=true;}
  lat.oninput=lon.oninput=clearAddress;
  apply.onclick=()=>{
   if(!lat.value.trim()||!lon.value.trim()){status.textContent=w.invalid;return;}
   const latitude=Number(lat.value), longitude=Number(lon.value);
   if(!validPoint(latitude,longitude)){status.textContent=w.invalid;return;}
   void change({...draft,latitude,longitude});
  };
  off.onclick=()=>void change(null);
  const form=this.querySelector<HTMLFormElement>(".mm-address-search");
  if(form&&resultSelect){
   form.onsubmit=async event=>{
    event.preventDefault();if(busy||searching)return;
    const query=form.querySelector("input")!.value.trim();
    if(query.length<3)return;
    searching=true;status.textContent=w.loading;resultSelect.hidden=true;
    try{
     results=await invoke<Point[]>("search_browser_location",{query});
     if(!this.isConnected)return;
     if(!results.length){status.textContent=w.none;return;}
     resultSelect.replaceChildren(new Option(w.choose,""),...results.map((p,i)=>new Option(p.address,String(i))));
     resultSelect.hidden=false;status.textContent="";
    }catch(e){status.textContent=w.none+" · "+String(e);}
    finally{searching=false;}
   };
   resultSelect.onchange=()=>{if(resultSelect.value!==""){const p=results[Number(resultSelect.value)];if(p)pick(p);}};
  }
  sync();
 }
}
if(!customElements.get("mm-location"))customElements.define("mm-location",BrowserLocation);
