// Multi Muse mobile • reuse the manager's account creation actions.
import { escapeHtml, getLanguage, tHtml } from "../i18n";
import type { ProviderInfo } from "../types";

export function mobileStart(
  providers: Map<string, ProviderInfo>,
  logo: (provider: ProviderInfo, className: string) => string,
  mark: (className: string) => string,
  plus: string
): string {
  const [headline, detail, all] = {
    id: ["Tambahkan akun pertama", "Pilih layanan AI untuk masuk. Setiap akun memiliki sesi browser sendiri.", "Lihat semua layanan"],
    en: ["Add your first account", "Choose an AI service to sign in. Each account has its own browser session.", "All services"],
    "zh-CN": ["添加第一个账号", "选择 AI 服务登录。每个账号都使用独立的浏览器会话。", "所有服务"]
  }[getLanguage()];
  const services = ["chatgpt", "gemini", "grok", "instinct"].map(id => {
    const provider = providers.get(id);
    if (!provider?.enabled) return "";
    return `<button type="button" data-quick-add-provider="${id}">
        ${logo(provider, "mm-service-logo")}
        <span>${escapeHtml(provider.shortName)}</span>
      </button>`;
  }).join("");
  return `<section class="mm-mobile-onboarding">
    <div class="mm-start">
      ${mark("mm-hero")}
      <h1>${headline}</h1><p>${detail}</p>
      <div class="mm-services">${services}</div>
      <button class="btn primary" type="button" id="mm-mobile-services">${all}</button>
      <button class="mm-address" type="button" data-quick-action="custom-provider">${plus}${tHtml("添加自定义 AI 站点")}</button>
    </div>
  </section>`;
}
