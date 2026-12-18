const gallery = document.querySelector(".gallery");
if (gallery) {
  const slides = [...document.querySelectorAll(".slide")];
  const count = gallery.querySelector("output");
  let current = 0;
  function show(offset) {
    slides[current].setAttribute("aria-hidden", "true");
    current = (current + offset + slides.length) % slides.length;
    slides[current].removeAttribute("aria-hidden");
    count.textContent = [current + 1, slides.length].map(n => String(n).padStart(2, "0")).join(" / ");
  }
  gallery.querySelectorAll("button").forEach((button, i) => {
    button.addEventListener("click", () => show(i ? 1 : -1));
  });
  gallery.hidden = false;
}

const filters = document.querySelector(".filters");
if (filters) {
  const groups = document.querySelectorAll(".group");
  const buttons = filters.querySelectorAll("button");
  buttons.forEach((button, index) => {
    button.addEventListener("click", () => {
      buttons.forEach(item => item.setAttribute("aria-pressed", String(item === button)));
      groups.forEach((group, i) => { group.hidden = index !== 0 && index !== i + 1; });
    });
  });
  filters.hidden = false;
}

const bar = document.querySelector(".bar");
const toggle = bar.querySelector(".toggle");
if (bar.querySelector(".nav a")) {
  bar.classList.add("enhanced");
  toggle.hidden = false;
  function setOpen(open) {
    bar.classList.toggle("open", open);
    toggle.setAttribute("aria-expanded", String(open));
    if (open) bar.querySelector(".nav a").focus();
  }
  document.addEventListener("click", event => {
    setOpen(toggle.contains(event.target) && !bar.classList.contains("open"));
  });
  document.addEventListener("keydown", event => {
    if (event.key === "Escape" && bar.classList.contains("open")) {
      setOpen(false);
      toggle.focus();
    }
  });
  bar.addEventListener("focusout", event => {
    if (!bar.contains(event.relatedTarget) && event.relatedTarget) setOpen(false);
  });
}
