import test from "node:test";
import assert from "node:assert/strict";
import vm from "node:vm";
import {readFileSync} from "node:fs";
import ts from "typescript";
import {parseSite} from "../src/multi/sites.ts";

const code=ts.transpileModule(readFileSync("src/multi/siteIcons.ts","utf8"),{compilerOptions:{module:ts.ModuleKind.CommonJS,target:ts.ScriptTarget.ES2022}}).outputText;
const image="data:image/png;base64,iVBORw0KGgo=";
function setup(initial=[],reply=image,avatar=false) {
  const saved=new Map([["mm-site-icons-v1",JSON.stringify(initial)]]);
  const calls=[];
  class Image {
    naturalWidth=32;naturalHeight=32;
    set src(value) { this.url=value; queueMicrotask(()=>this.onload?.()); }
  }
  const entry={dataset:{mmSiteIcon:"https://ai.example.org",mmIconClass:"logo",mmIconAvatar:avatar?"true":undefined},parentElement:{classList:{add(name){entry.parentClass=name;}}},isConnected:true,getAttribute:()=>"AI",replaceWith:img=>entry.replaced=img};
  const exports={};
  vm.runInNewContext(code,{exports,require:p=>p==="./sites"?{parseSite}:{invoke:async(cmd,args)=>{calls.push([cmd,args]);return reply}},
    localStorage:{getItem:k=>saved.get(k),setItem:(k,v)=>saved.set(k,v)},Image,document:{querySelectorAll:()=>[entry]},URL,Date,Promise,Map,JSON});
  return {exports,saved,calls,entry};
}
test("website icon is fetched once, stripped of query, cached, and replaces placeholder",async()=>{
  const s=setup();
  const [a,b]=await Promise.all([s.exports.discoverIcon("https://ai.example.org/a?token=example#hash"),s.exports.discoverIcon("https://ai.example.org/")]);
  assert.equal(a,image);assert.equal(b,image);
  assert.equal(s.calls.length,1);
  assert.equal(s.calls[0][1].url,"https://ai.example.org/a");
  assert.equal(s.entry.replaced.url,image);
  assert.equal(s.exports.cachedIcon("https://ai.example.org"),image);
  assert.equal(JSON.parse(s.saved.get("mm-site-icons-v1"))[0][1].icon,image);
});
test("failed or unsafe icons keep fallback and do not retry repeatedly",async()=>{
  const s=setup([],"https://example.org/icon.png");
  assert.equal(await s.exports.discoverIcon("https://ai.example.org"),undefined);
  assert.equal(await s.exports.discoverIcon("https://ai.example.org"),undefined);
  assert.equal(s.calls.length,1);
  assert.equal(s.entry.replaced,undefined);
  assert.equal(await s.exports.discoverIcon("http://ai.example.org"),undefined);
  assert.equal(await s.exports.discoverIcon("https://name:pw@ai.example.org"),undefined);
});

test("website logo also fills an account avatar without replacing its container or status badges",async()=>{
  const s=setup([],image,true);
  await s.exports.discoverIcon("https://ai.example.org");
  assert.equal(s.entry.parentClass,"has-photo");
  assert.equal(s.entry.replaced.url,image);
});
