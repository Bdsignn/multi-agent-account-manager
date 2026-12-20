// Multi Muse • recognition runs locally. Only match a complete, trusted hostname suffix.
function site(name: string, shortName: string, host: string, file: string,
    allowedHosts = "", aliases: string[] = [], monoDark = false) {
  return {
    name, shortName, entryUrl: 'https://' + host + '/', allowedHosts,
    hosts: [host, ...aliases], logo: { src: '/logos/' + file, fullBleed: false, monoDark }
  };
}
const sites = [
  site("ChatGPT", "GPT", "chatgpt.com", "openai.svg", "auth.openai.com, openai.com", ["chat.openai.com"], true),
  site("Claude", "Claude", "claude.ai", "claude-color.svg", "accounts.google.com"),
  site("Gemini", "Gemini", "gemini.google.com", "gemini-color.svg", "accounts.google.com"),
  site("DeepSeek", "DS", "chat.deepseek.com", "deepseek-color.svg", "", ["deepseek.com"]),
  site("Kimi", "Kimi", "kimi.com", "kimi-color.svg", "kimi.moonshot.cn", ["kimi.moonshot.cn"]),
  site("Grok", "Grok", "grok.com", "grok.svg", "x.ai, accounts.x.ai", [], true),
  site("Instinct", "Instinct", "app.instinct.com", "instinct.png", "", ["instinct.com"]),
  site("Perplexity", "Perplexity", "perplexity.ai", "perplexity-color.svg"),
  site("Qwen", "Qwen", "chat.qwen.ai", "qwen-color.svg", "", ["qwen.ai","tongyi.aliyun.com"]),
  site("Copilot", "Copilot", "copilot.microsoft.com", "copilot-color.svg"),
  site("Le Chat", "Mistral", "chat.mistral.ai", "mistral-color.svg"),
  site("Poe", "Poe", "poe.com", "poe-color.svg"),
  site("Meta AI", "Meta AI", "meta.ai", "metaai-color.svg"),
  site("NotebookLM", "NotebookLM", "notebooklm.google.com", "notebooklm.svg", "accounts.google.com", [], true),
  site("Hugging Face", "HF", "huggingface.co", "huggingface-color.svg"),
  site("Z.ai", "Z.ai", "chat.z.ai", "zai.svg", "", ["z.ai"], true),
  site("ChatGLM", "ChatGLM", "chatglm.cn", "chatglm-color.svg"),
  site("Yuanbao", "Yuanbao", "yuanbao.tencent.com", "yuanbao-color.svg")
];
export const CUSTOM_SITE_PRESETS = sites.slice(0, 8);
export function parseSite(input: string): URL | undefined {
  const raw = input.trim();
  if (!raw || /[\\\s]/.test(raw)) return;
  try {
    const url = new URL(/^[a-z][a-z0-9+.-]*:/i.test(raw) ? raw : 'https://' + raw);
    if (url.protocol !== 'https:' || url.username || url.password || !url.hostname.includes('.')) return;
    return url;
  } catch { return; }
}
export function identifySite(input: string) {
  const url = parseSite(input);
  if (!url) return;
  const domain = url.hostname.toLowerCase().replace(/\.$/, "");
  const known = sites.find(s => s.hosts.some(h => domain === h || domain.endsWith("." + h)));
  if (known) return known;
  const label = domain.replace(/^(www|app|chat)\./, "").split(".")[0];
  if (!label || !domain.split(".").every(Boolean)) return;
  const name = (label[0].toUpperCase() + label.slice(1)).slice(0, 32);
  return { name, shortName: name.slice(0,12), allowedHosts: "", logo: undefined };
}
