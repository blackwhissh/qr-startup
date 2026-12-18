document.addEventListener("click", event => {
  if (event.target.closest("[data-group], .group-toggle")) {
    window.parent.postMessage("karte-demo-menu", location.origin);
  }
  const link = event.target.closest("a");
  if (!link) return;
  event.preventDefault();
  if (link.dataset.track === "review") {
    window.parent.postMessage("karte-demo-review", location.origin);
  } else if (link.getAttribute("href") === "#menu") {
    window.parent.postMessage("karte-demo-menu", location.origin);
    document.getElementById("menu")?.scrollIntoView();
  }
});
