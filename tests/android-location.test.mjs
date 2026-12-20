import test from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';

const script = readFileSync(new URL('../src-tauri/plugins/account-session/android/src/main/assets/mm-browser-point.js', import.meta.url), 'utf8');
function setup(allow=true, protocol="https:") {
  const native = {getCurrentPosition(){},watchPosition(){},clearWatch(){}};
  const geo = Object.create(native);
  let prompts=0;
  const context=vm.createContext({
    navigator:{geolocation:geo,language:"id",permissions:{query:async d=>({state:"native-"+d.name})}},location:{protocol,origin:protocol+"//test.example"},
    document:{},EventTarget,Event,confirm:()=>{prompts++;return allow;},setTimeout
  });
  vm.runInContext("window=this; window.top=window",context);
  return {
    context,geo,native,
    prompts:()=>prompts,
    apply:point=>vm.runInContext(script.replace("/*POINT*/null",JSON.stringify(point)),context),
    reset:()=>vm.runInContext("window.__multiMusePoint?.(null)",context)
  };
}
test("Android account page requires consent, reports changes and restores its original methods",async()=>{
  const s=setup();
  s.apply([-6.1754,106.8272]);
  assert.equal(s.prompts(),0);
  const point=await new Promise((resolve,reject)=>s.geo.getCurrentPosition(resolve,reject));
  assert.equal(point.coords.latitude,-6.1754);
  const observed=[];
  const id=s.geo.watchPosition(p=>observed.push(p.coords.longitude));
  await new Promise(r=>setTimeout(r,12));
  s.apply([1.29,103.85]);
  await new Promise(r=>setTimeout(r,12));
  s.geo.clearWatch(id);
  s.apply([0,0]);
  await new Promise(r=>setTimeout(r,12));
  assert.deepEqual(observed,[106.8272,103.85]);
  assert.equal(s.prompts(),1);
  s.reset();
  assert.equal(s.geo.getCurrentPosition,s.native.getCurrentPosition);
  assert.equal(s.geo.watchPosition,s.native.watchPosition);
  assert.equal(s.geo.clearWatch,s.native.clearWatch);
});
test("Android location is not shared after a refusal or on insecure or embedded pages",async()=>{
  const s=setup(false);
  s.apply([-6,106]);
  const error=await new Promise((resolve,reject)=>s.geo.getCurrentPosition(reject,resolve));
  assert.equal(error.code,1);
  const http=setup(true,'http:');
  http.apply([0,0]);
  assert.equal(http.geo.getCurrentPosition,http.native.getCurrentPosition);
  const frame=setup();
  frame.context.top={};
  frame.apply([0,0]);
  assert.equal(frame.geo.getCurrentPosition,frame.native.getCurrentPosition);
});

test("Geolocation permissions track consent and other permissions are untouched",async()=>{
  const s=setup();
  const permissions=s.context.navigator.permissions;
  const original=permissions.query;
  s.apply([7,8]);
  const status=await permissions.query({name:"geolocation"});
  assert.equal(status.state,"prompt");
  assert.equal((await permissions.query({name:"camera"})).state,"native-camera");
  let changes=0;
  status.addEventListener("change",()=>changes++);
  await new Promise((resolve,reject)=>s.geo.getCurrentPosition(resolve,reject));
  assert.equal(status.state,"granted");
  assert.equal(changes,1);
  s.reset();
  assert.equal(permissions.query,original);
  const denied=setup(false);
  denied.apply([7,8]);
  const refusal=await denied.context.navigator.permissions.query({name:"geolocation"});
  await new Promise((resolve,reject)=>denied.geo.getCurrentPosition(reject,resolve));
  assert.equal(refusal.state,"denied");
});
