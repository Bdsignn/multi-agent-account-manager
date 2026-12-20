// Run with Node 24 from the repository root.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, existsSync } from "node:fs";
import { identifySite, parseSite, CUSTOM_SITE_PRESETS } from "../src/multi/sites.ts";
import { indonesian } from "../src/locales/id.ts";

test("recognition uses hostname boundaries and local icons", () => {
  for (const preset of CUSTOM_SITE_PRESETS) {
    const s = identifySite(preset.entryUrl);
    assert.equal(s.name, preset.name);
    assert.ok(existsSync("public" + s.logo.src));
  }
  assert.equal(identifySite("CHATGPT.com/a?x=3").name, "ChatGPT");
  assert.equal(identifySite("https://chat.openai.com/").name, "ChatGPT");
  assert.equal(identifySite("https://grok.com.example.org/").logo, undefined);
  assert.equal(identifySite("https://notclaude.ai/").logo, undefined);
  assert.equal(identifySite("https://example.org/?q=claude.ai").name, "Example");
  for (const url of ["http://example.org/", "file:///tmp/a", "javascript:void(0)", "https://x@y.org/"]) {
    assert.equal(parseSite(url),undefined);
  }
});
test("map covers all entries and points are valid", () => {
  const regions = JSON.parse(readFileSync("src/multi/regions.json"));
  assert.equal(regions.length,250);
  assert.equal(new Set(regions.map(r=>r.code)).size,250);
  for (const r of regions) {
    assert.ok(r.id && r.en && r.zh && /^[A-Z]{2}$/.test(r.code));
    assert.ok(Math.abs(r.lat)<=90 && Math.abs(r.lon)<=180);
    assert.match(r.d,/^[MLZ0-9., -]*$/);
  }
  assert.equal(regions.find(r=>r.code==="ID").lat,-6.1754);
});
test("Indonesian labels and placeholders", () => {
  assert.equal(indonesian["新增 {0} 账号"],"Tambah akun {0}");
  assert.equal(indonesian["关闭"],"Tutup");
  const placeholders = s => [...new Set(s.match(/\{[0-9]+\}/g) || [])].sort();
  for (const [key,value] of Object.entries(indonesian)) {
    assert.deepEqual(placeholders(value),placeholders(key),key);
  }
});
test("update source belongs to the fork", () => {
  const rs = readFileSync("src-tauri/src/updater.rs","utf8");
  assert.ok(rs.includes("https://github.com/Bdsignn/multi-agent-account-manager/releases/latest/download/latest.json"));
  assert.ok(!rs.split("#[cfg(test)]")[0].includes("ldjx7/multi-agent-account-manager/releases/"));
});

test("new manager commands have IPC permission and registration",()=>{
  const build=readFileSync("src-tauri/build.rs","utf8");
  const capability=JSON.parse(readFileSync("src-tauri/capabilities/manager.json","utf8"));
  const lib=readFileSync("src-tauri/src/lib.rs","utf8");
  for(const command of ["discover_site_icon","search_browser_location","browser_location","set_browser_location"]){
    assert.ok(build.includes('"'+command+'"'),command);
    assert.ok(capability.permissions.includes("allow-"+command.replaceAll("_","-")),command);
    assert.ok(lib.includes("::"+command+","),command);
  }
});
