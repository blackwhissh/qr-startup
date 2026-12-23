(() => {
  const year = document.getElementById("year");
  if (year) year.textContent = String(new Date().getFullYear());

  const toggle = document.querySelector(".toggle");
  const nav = document.getElementById("navigation");
  function setMenu(open) {
    toggle.setAttribute("aria-expanded", String(open));
    nav.classList.toggle("open", open);
    if (open) nav.querySelector("a").focus();
  }
  document.addEventListener("focusin", event => {
    if (!nav.contains(event.target) && event.target !== toggle) setMenu(false);
  });
  function toggleMenu() {
    setMenu(!nav.classList.contains("open"));
  }
  toggle.addEventListener("click", toggleMenu);
  document.addEventListener("click", event => {
    if (!toggle.contains(event.target)) setMenu(false);
  });
  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && nav.classList.contains("open")) {
      setMenu(false);
      toggle.focus();
    }
  });

  const code = qrcode(0, "M");
  code.addData(new URL("/business/demo/?lang=" + document.documentElement.lang, location.origin).href);
  code.make();
  document.getElementById("code").innerHTML = code.createSvgTag(4, 16);

  const nodes = document.querySelectorAll(".reveal");
  if (!nodes.length || window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    nodes.forEach((node) => node.classList.add("is-in"));
    return;
  }

  const observer = new IntersectionObserver(
    (entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue;
        entry.target.classList.add("is-in");
        observer.unobserve(entry.target);
      }
    },
    { rootMargin: "0px 0px -2% 0px", threshold: 0.08 }
  );

  nodes.forEach((node) => observer.observe(node));
})();
