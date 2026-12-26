(function () {
  if (!window.chrome || !chrome.storage) return;
  chrome.storage.local.get(["dark_enabled"], function (data) {
    if (data.dark_enabled === false) return;
    document.documentElement.classList.add("rrf-dark-pages");
  });
})();
