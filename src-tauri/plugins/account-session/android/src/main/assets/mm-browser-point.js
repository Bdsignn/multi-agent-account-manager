// Multi Muse • opt-in position preview. No device sensor or Android bridge is exposed.
(function (point) {
  if (window.top !== window || location.protocol !== "https:" || !navigator.geolocation) return;
  if (document.permissionsPolicy?.allowsFeature("geolocation") === false ||
      document.featurePolicy?.allowsFeature("geolocation") === false) return;
  const geo = navigator.geolocation;
  if (typeof window.__multiMusePoint === "function") {
    window.__multiMusePoint(point);
    return;
  }
  const names = ["getCurrentPosition", "watchPosition", "clearWatch"];
  const saved = names.map(name => Object.getOwnPropertyDescriptor(geo, name));
  const clearOriginal = geo.clearWatch.bind(geo);
  const watches = new Map();
  let allowed = null;
  let nextId = 1000000000;
  function respond(ok, fail, watchId) {
    setTimeout(() => {
      if (!point || (watchId && !watches.has(watchId))) return;
      if (allowed === null) {
        const lang = navigator.language.split("-")[0];
        const message = lang === "zh" ? "是否允许该网站使用模拟位置？" :
          lang === "en" ? "Allow this site to use your simulated location?" :
          "Izinkan situs ini memakai lokasi simulasi?";
        allowed = window.confirm(location.origin + "\n" + message);
      }
      if (!allowed) {
        watches.delete(watchId);
        if (typeof fail === "function") fail({
          code: 1, message: "Location permission denied",
          PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3
        });
        return;
      }
      const [latitude, longitude] = point;
      const coords = {latitude, longitude, accuracy:100, altitude:null, altitudeAccuracy:null, heading:null, speed:null};
      ok({coords, timestamp:Date.now()});
    }, 0);
  }
  function restore() {
    watches.clear();
    names.forEach((name,i) => {
      if (saved[i]) Object.defineProperty(geo, name, saved[i]);
      else delete geo[name];
    });
    delete window.__multiMusePoint;
  }
  const methods = {
    getCurrentPosition(ok,fail) {
      if (typeof ok !== "function") throw new TypeError("Callback required");
      respond(ok,fail);
    },
    watchPosition(ok,fail) {
      if (typeof ok !== "function") throw new TypeError("Callback required");
      const id = ++nextId;
      watches.set(id,[ok,fail]);
      respond(ok,fail,id);
      return id;
    },
    clearWatch(id) {
      if (!watches.delete(Number(id))) clearOriginal(id);
    }
  };
  try {
    names.forEach(name=>Object.defineProperty(geo,name,{value:methods[name],configurable:true}));
    Object.defineProperty(window,"__multiMusePoint",{configurable:true,value(next) {
      if (next === null) {point=null;restore();return;}
      if (!Array.isArray(next) || next.length !== 2 || !next.every(Number.isFinite)) return;
      point=next;
      watches.forEach(([ok,fail],id)=>respond(ok,fail,id));
    }});
  } catch { restore(); }
})(/*POINT*/null);
