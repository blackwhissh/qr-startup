applyScheduledMenu();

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

function applyScheduledMenu() {
  const node = document.getElementById("menu-schedule");
  if (!node || typeof resolveServiceMenu !== "function") return;
  let brand;
  try {
    brand = JSON.parse(node.textContent);
  } catch (error) {
    return;
  }
  const groups = resolveServiceMenu(brand, scheduleNow(brand));
  const host = document.querySelector("#menu .groups");
  if (!host) return;
  const lang = document.documentElement.lang || "de";
  host.replaceChildren();
  groups.forEach((group) => {
    const section = document.createElement("section");
    section.className = "group";
    if (group.id) section.dataset.groupId = group.id;
    const title = document.createElement("h3");
    title.textContent = group.title || "";
    section.append(title);
    const dishes = document.createElement("div");
    dishes.className = "dishes";
    (group.items || []).forEach((item) => {
      if (!item || !item.name) return;
      const row = document.createElement("div");
      row.className = item.available === false ? "dish sold-out" : "dish";
      if (item.id) row.dataset.itemId = item.id;
      const copy = document.createElement("div");
      const name = document.createElement("strong");
      name.textContent = item.name;
      copy.append(name);
      if (item.available === false) {
        const sold = document.createElement("small");
        sold.className = "sold-out-label";
        sold.textContent = lang === "en" ? "Sold out" : lang === "ka" ? "ამოწურულია" : "Ausverkauft";
        copy.append(sold);
      }
      row.append(copy);
      if (item.price) {
        const price = document.createElement("b");
        price.textContent = item.price;
        row.append(price);
      }
      dishes.append(row);
    });
    section.append(dishes);
    host.append(section);
  });
}

function scheduleNow(brand) {
  if (!brand.allowTimePreview) return new Date();
  const at = new URLSearchParams(location.search).get("at");
  if (!at) return new Date();
  const zone = brand.timezone || "UTC";
  const clock = at.match(/^(\d{2}):(\d{2})$/);
  const full = at.match(/^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})$/);
  if (!clock && !full) return new Date();
  const day = full ? full[1] : new Intl.DateTimeFormat("en-CA", { timeZone: zone, year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
  const hour = Number(full ? full[2] : clock[1]);
  const minute = Number(full ? full[3] : clock[2]);
  const guess = new Date(`${day}T${String(hour).padStart(2, "0")}:${String(minute).padStart(2, "0")}:00Z`);
  const offset = zoneOffsetMs(zone, guess);
  const corrected = new Date(guess.getTime() - offset);
  const second = zoneOffsetMs(zone, corrected);
  return second === offset ? corrected : new Date(guess.getTime() - second);
}

function zoneOffsetMs(zone, date) {
  const part = new Intl.DateTimeFormat("en-US", { timeZone: zone, timeZoneName: "longOffset" })
    .formatToParts(date)
    .find((item) => item.type === "timeZoneName");
  const match = (part ? part.value : "").match(/GMT([+-])(\d{1,2})(?::(\d{2}))?/i);
  if (!match) return 0;
  const sign = match[1] === "-" ? -1 : 1;
  return sign * (Number(match[2]) * 60 + Number(match[3] || 0)) * 60 * 1000;
}
