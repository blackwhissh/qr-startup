document.addEventListener("click", event => {
  const link = event.target.closest("a");
  if (!link) return;
  event.preventDefault();
  if (link.dataset.track === "review") {
    window.parent.postMessage("karte-demo-review", location.origin);
  } else if (link.getAttribute("href") === "#menu") {
    document.getElementById("menu")?.scrollIntoView();
  }
});
