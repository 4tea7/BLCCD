/* The chrome.* surface RRF exposes to bundled extensions.
   storage.local is namespaced per extension and persisted in localStorage, so a
   popup and a content script see the same data without a host-side store. */
(function () {
  if (window.chrome && window.chrome.rrf) return;
  var ns = "__rrf_ext_" + (typeof __rrfExt === "string" ? __rrfExt : "page") + "__";
  function load() {
    try { return JSON.parse(localStorage.getItem(ns) || "{}"); } catch (e) { return {}; }
  }
  function save(obj) { try { localStorage.setItem(ns, JSON.stringify(obj)); } catch (e) {} }
  var chrome = window.chrome || {};
  chrome.runtime = chrome.runtime || {};
  chrome.runtime.id = typeof __rrfExt === "string" ? __rrfExt : "rrf.unknown";
  chrome.runtime.getURL = function (p) { return "file:///android_asset/ext/" + chrome.runtime.id + "/" + p; };
  chrome.runtime.sendMessage = function (msg, cb) { if (cb) cb(null); };
  chrome.storage = {
    local: {
      get: function (keys, cb) {
        var all = load();
        var out = {};
        if (keys == null) out = all;
        else if (typeof keys === "string") out[keys] = all[keys];
        else if (Array.isArray(keys)) keys.forEach(function (k) { out[k] = all[k]; });
        else Object.keys(keys).forEach(function (k) { out[k] = all[k] !== undefined ? all[k] : keys[k]; });
        if (cb) cb(out);
        return Promise.resolve(out);
      },
      set: function (items, cb) {
        var all = load();
        Object.keys(items).forEach(function (k) { all[k] = items[k]; });
        save(all);
        if (cb) cb();
        return Promise.resolve();
      },
      remove: function (key, cb) {
        var all = load(); delete all[key]; save(all); if (cb) cb(); return Promise.resolve();
      }
    }
  };
  chrome.storage.onChanged = { addListener: function () {} };
  window.chrome = chrome;
})();
