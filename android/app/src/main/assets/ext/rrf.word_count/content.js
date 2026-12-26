(function () {
  try {
    if (!document.body) return;
    var text = document.body.innerText || "";
    var words = text.trim().split(/\s+/).filter(function (w) { return w.length > 0; }).length;
    var minutes = Math.max(1, Math.round(words / 220));
    if (window.chrome && chrome.storage) {
      chrome.storage.local.set({
        last_count: words,
        last_minutes: minutes,
        last_url: location.href
      });
    }
  } catch (e) {}
})();
