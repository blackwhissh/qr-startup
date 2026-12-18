"use strict";

const english = new URLSearchParams(location.search).get("lang") === "en";
const t = (de, en) => english ? en : de;
const byId = id => document.getElementById(id);
const stage = byId("stage");
const controls = byId("controls");
const home = english ? "/business/en/" : "/business/";
const steps = [
  { label: t("Ankunft", "Arrival"), time: "19:10", title: t("Ein Tisch am Fenster.", "A table by the window."), copy: t("Es duftet nach frischem Brot. Du nimmst am Fenster Platz. Neben dem Wasserglas steht eine kleine Karte mit einem QR-Code.", "The café smells of fresh bread. You settle into a window seat. Beside your water glass is a small table stand with a QR code."), action: t("Am Tisch Platz nehmen", "Take a seat") },
  { label: t("Aufsteller", "Table stand"), time: "19:12", title: t("Was gibt’s heute?", "What’s for dinner?"), copy: t("Der erste Code steht direkt auf dem Tisch. Tippe auf den Aufsteller, um ihn wie mit deiner Handykamera zu scannen.", "The first code is on the table. Tap the stand to scan it, just as you would with your phone camera."), action: t("Tischcode scannen", "Scan the table code") },
  { label: t("Speisekarte", "Menu"), time: "19:12", title: t("Die Küche auf dem Handy.", "The menu in your hands."), copy: t("Die Gästeseite von Linden öffnet sich. Tippe auf ein Gerichtfoto oder öffne die Karte und schau, was die Küche heute anbietet.", "Linden’s guest page opens on your phone. Tap a dish photo or open the menu to see what the kitchen is serving."), action: t("Nach dem Essen weiter", "Finish dinner") },
  { label: t("Rechnung", "Bill"), time: "20:35", title: t("Die Rechnung, bitte.", "The bill, please."), copy: t("Mit der Rechnung kommt ein zweiter QR-Code. Scanne den kleinen Zettel, bevor du aufbrichst.", "A second QR code arrives with the bill. Scan the paper slip before you head out."), action: t("Rechnungscode scannen", "Scan the bill code") },
  { label: t("Gästeseite", "Guest page"), time: "20:36", title: t("Wie war dein Abend?", "How was your evening?"), copy: t("Es ist dieselbe Linden-Seite. Weil du den Code auf der Rechnung gescannt hast, steht die Google-Bewertung jetzt an erster Stelle.", "It’s the same Linden page. This time you scanned the bill, so writing a Google review is the first action."), action: t("Google-Bewertung öffnen", "Open Google review") },
  { label: t("Bewertung", "Review"), time: "20:37", title: t("Ein paar Worte zum Essen.", "A few words about dinner."), copy: t("Auf Google würdest du jetzt Sterne vergeben und deinen Eindruck schildern. Probiere es hier aus. Deine Bewertung bleibt in dieser Demo.", "On Google you would choose a star rating and describe your visit. Try it here. Your review stays in this demo."), action: t("Demo-Bewertung abgeben", "Submit demo review") },
  { label: t("Anmeldung", "Owner login"), time: "21:45", title: t("Jetzt gehört der Desk dir.", "Now take the owner’s seat."), copy: t("Die letzten Tische sind abgeräumt. Melde dich mit dem vorbereiteten Demokonto im Linden-Desk an und schau dir den Abend aus Sicht des Café-Teams an.", "The last tables are clear. Sign in with the prepared demo account to see the evening from the café owner’s side."), action: t("Mit Demokonto anmelden", "Sign in with demo account") },
  { label: t("Auswertung", "Analytics"), time: "21:46", title: t("Was hat der Abend gebracht?", "What did the evening bring?"), copy: t("Vergleiche die Scans am Tisch und an der Rechnung. Öffne anschließend die Bewertungen, um den Beispieltext des Abends zu lesen.", "Compare the table and bill scans, then open Reviews to read the sample feedback from the evening."), action: t("Demo erneut starten", "Replay the demo") }
];

const sample = t("Der Lachs war wunderbar, und am Fenster hätten wir noch Stunden sitzen können.", "The salmon was lovely, and we could have stayed at that window table for hours.");
const scannedEntry = { "#menu": 2, "#review": 4 };
let current = scannedEntry[location.hash] ?? 0;
const visit = new Set();
if (current === 2) visit.add("table");
if (current === 4) visit.add("bill");
let visited = current;
let rating = 5;
let note = "";
let submittedReview = null;
let scanTimer;
let panel = 0;

document.documentElement.lang = english ? "en" : "de";
document.title = t("Ein Abend im Linden · Karte", "An evening at Linden · Karte");
byId("home").href = byId("exit").href = home;
const exitLabel = t("Zur Business-Seite", "Back to business page");
byId("exit").setAttribute("aria-label", exitLabel);
byId("exit").querySelector("span").textContent = exitLabel;
const languages = document.querySelector(".langs");
languages.setAttribute("aria-label", t("Sprache", "Language"));
languages.querySelector('a[lang="' + document.documentElement.lang + '"]').setAttribute("aria-current", "true");
if (Object.hasOwn(scannedEntry, location.hash)) {
  for (const link of languages.querySelectorAll("a")) link.hash = location.hash;
}
byId("page-title").innerHTML = t("Ein Abend im <em>Linden.</em>", "An evening at <em>Linden.</em>");
byId("demo-label").textContent = t("Interaktive Demo", "Interactive demo");
byId("journey").ariaLabel = t("Schritte der Demo", "Demo steps");

function button(label, fn, className = "") {
  const el = document.createElement("button");
  el.type = "button";
  el.textContent = label;
  el.className = className;
  el.addEventListener("click", fn);
  return el;
}

// Each load or replay starts an independent walkthrough. Only fixed action labels leave the page.
let runId = globalThis.crypto?.randomUUID?.();
let sequence = 0;
function observe(action) {
  if (!runId) return;
  const body = JSON.stringify({run: runId, seq: ++sequence, step: current + 1,
    action, lang: english ? "en" : "de"});
  const send = () => fetch("/api/demo/events", {
    method: "POST", headers: {"Content-Type": "application/json"}, body, keepalive: true
  });
  send().then(response => {
    if (response.status >= 500) return send();
  }, send).catch(() => {});
}

function advance() {
  if (current === 1) visit.add("table");
  if (current === 3) visit.add("bill");
  if (current === 4) visit.add("click");
  const actions = ["next", "table-scan", "next", "bill-scan", "open-review", "submit-review", "owner-signin"];
  go(current + 1, actions[current]);
}

function go(index, action) {
  clearTimeout(scanTimer);
  if (index === 0 && current === 7) {
    visited = 0;
    visit.clear();
    runId = globalThis.crypto?.randomUUID?.();
    sequence = 0;
    action = "replay";
    submittedReview = null;
    rating = 5;
    note = "";
    panel = 0;
    history.replaceState(null, "", location.pathname + location.search);
  }
  current = index;
  observe(action);
  visited = Math.max(visited, index);
  render();
  byId("chapter-title").focus({preventScroll: true});
  if (matchMedia("(max-width: 720px)").matches) {
    byId("chapter-meta").scrollIntoView({block: "start"});
  }
}

function renderSteps() {
  byId("steps").replaceChildren(...steps.map((step, index) => {
    const item = document.createElement("li");
    const jump = button(step.label, () => go(index, "revisit"));
    jump.dataset.number = String(index + 1).padStart(2, "0");
    jump.disabled = index > visited;
    if (index === current) jump.setAttribute("aria-current", "step");
    item.append(jump);
    return item;
  }));
}

function scan() {
  if (stage.classList.contains("scanning")) return;
  stage.classList.add("scanning");
  scanTimer = setTimeout(advance, matchMedia("(prefers-reduced-motion: reduce)").matches ? 0 : 650);
}

function qrMarkup(href) {
  const qr = qrcode(0, "Q");
  qr.addData(href);
  qr.make();
  return qr.createSvgTag({ cellSize: 2, margin: 8, scalable: true });
}

function paper(bill) {
  const scanCard = button("", scan, bill ? "print-card is-pocket" : "print-card");
  scanCard.setAttribute("aria-label", steps[current].action);
  const url = new URL("/business/demo/", location.origin);
  if (english) url.searchParams.set("lang", "en");
  url.hash = bill ? "review" : "menu";
  const instruction = bill
    ? t("Bewertung auf dem Handy", "Review on your phone")
    : t("Menü auf dem Handy", "Menu on your phone");
  if (bill) {
    scanCard.innerHTML =
      '<span class="print-body">' +
      '<span class="print-name">Linden</span>' +
      '<span class="print-line">' + instruction + "</span>" +
      '<span class="qr-frame"></span>' +
      "</span>";
  } else {
    scanCard.innerHTML =
      '<span class="print-photo"><img src="/img/linden-room.jpg" alt=""><span class="print-name">Linden</span></span>' +
      '<span class="print-body">' +
      '<span class="print-headline">' + t("Ein Tisch für den Mittag und den Abend.", "A table for midday and evening.") + "</span>" +
      '<span class="print-line">' + instruction + "</span>" +
      '<span class="qr-frame"></span>' +
      "</span>";
  }
  scanCard.querySelector(".qr-frame").innerHTML = qrMarkup(url.href);
  const svg = scanCard.querySelector("svg");
  if (svg) svg.setAttribute("role", "img");
  stage.append(scanCard);
}

function phone(bill) {
  const frame = document.createElement("iframe");
  frame.title = t("Interaktive Linden-Gästeseite", "Interactive Linden guest page");
  frame.src = "/business/demo/guest.html?brand=cafe&entry=" + (bill ? "review" : "menu") + "&at=19:30&lang=" + (english ? "en" : "de");
  const device = document.createElement("div");
  device.className = "phone";
  device.append(frame);
  stage.append(device);
}

window.addEventListener("message", event => {
  const frame = stage.querySelector("iframe");
  if (!frame || event.origin !== location.origin || event.source !== frame.contentWindow) return;
  if (current === 4 && event.data === "karte-demo-review") advance();
  if (current === 2 && event.data === "karte-demo-menu") observe("menu-open");
});

function review() {
  const card = document.createElement("form");
  card.className = "surface review";
  card.id = "review-form";
  card.innerHTML = '<p class="small-label">Google · ' + t("Demoansicht", "Demo preview") + '</p><h3>Linden Café</h3>' +
    '<fieldset><legend>' + t("Deine Bewertung", "Your rating") + '</legend><div class="stars"></div></fieldset>' +
    '<label for="note">' + t("Deine Rezension", "Your review") + '</label><textarea id="note" required maxlength="500" rows="3"></textarea>';
  const stars = card.querySelector(".stars");
  for (let value = 1; value <= 5; value++) {
    const label = document.createElement("label");
    const radio = document.createElement("input");
    radio.type = "radio";
    radio.name = "rating";
    radio.value = String(value);
    radio.checked = value === rating;
    radio.setAttribute("aria-label", value + t(" von 5 Sternen", " out of 5 stars"));
    radio.addEventListener("change", () => { rating = value; });
    const star = document.createElement("span");
    star.textContent = "★";
    star.setAttribute("aria-hidden", "true");
    label.append(radio, star);
    stars.append(label);
  }
  const field = card.querySelector("textarea");
  field.value = note;
  field.addEventListener("input", () => { note = field.value; field.setCustomValidity(""); });
  const actions = document.createElement("div");
  actions.className = "review-actions";
  actions.append(button(t("Beispieltext einsetzen", "Use sample review"), () => {
    field.value = note = sample;
    field.setCustomValidity("");
    field.focus();
  }, "text-btn"));
  const submit = document.createElement("button");
  submit.type = "submit";
  submit.className = "btn primary";
  submit.textContent = steps[current].action;
  actions.append(submit);
  card.append(actions);
  card.addEventListener("submit", event => {
    event.preventDefault();
    if (!field.value.trim()) {
      field.setCustomValidity(t("Bitte schreibe ein paar Worte.", "Please write a few words."));
      field.reportValidity();
      return;
    }
    note = field.value.trim();
    submittedReview = { rating, note };
    advance();
  });
  stage.append(card);
}

function login() {
  const card = document.createElement("div");
  card.className = "surface login";
  card.innerHTML = '<p class="small-label">Karte Desk</p><h3>' + t("Willkommen zurück.", "Welcome back.") + '</h3>' +
    '<p class="account"><b>LC</b><span><strong>Linden Café</strong><small>' + t("Inhaberkonto · Demo", "Owner account · Demo") + '</small></span></p>';
  card.append(button(steps[current].action, advance, "btn primary"));
  stage.append(card);
}

const tabs = [t("Übersicht", "Overview"), t("Platzierungen", "Placements"), t("Bewertungen", "Reviews")];

function sparkline(values, color) {
  const width = 220;
  const height = 64;
  const max = Math.max(...values, 1);
  const step = width / Math.max(values.length - 1, 1);
  const points = values.map((value, index) => {
    const x = (index * step).toFixed(1);
    const y = (height - (value / max) * (height - 8) - 4).toFixed(1);
    return x + "," + y;
  }).join(" ");
  const area = "0," + height + " " + points + " " + width + "," + height;
  return '<svg class="graph" viewBox="0 0 ' + width + " " + height + '" role="img" aria-hidden="true">' +
    '<polygon points="' + area + '" fill="' + color + '" fill-opacity="0.18"></polygon>' +
    '<polyline points="' + points + '" fill="none" stroke="' + color + '" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"></polyline>' +
    "</svg>";
}

function barChart(rows) {
  const max = Math.max(...rows.map(row => row.value), 1);
  return rows.map(row => {
    const width = Math.round((row.value / max) * 100);
    return '<div class="bar-row"><span>' + row.label + "</span><strong>" + row.value +
      '</strong><i style="--share:' + width + '%"></i></div>';
  }).join("");
}

function dashboard() {
  const card = document.createElement("div");
  card.className = "surface desk";
  card.innerHTML = '<p class="small-label">Karte Desk · ' + t("Demodaten", "Demo data") + '</p><h3>Linden Café</h3><div class="desk-nav"></div><div class="report"></div>';
  const nav = card.querySelector(".desk-nav");
  const report = card.querySelector(".report");
  // Sample Monday–Sunday activity before the guest in this walkthrough arrives.
  const week = [
    { day: t("Mo", "Mon"), table: 18, bill: 8, entrance: 3, clicks: 4 },
    { day: t("Di", "Tue"), table: 16, bill: 7, entrance: 4, clicks: 5 },
    { day: t("Mi", "Wed"), table: 22, bill: 10, entrance: 3, clicks: 6 },
    { day: t("Do", "Thu"), table: 25, bill: 13, entrance: 5, clicks: 8 },
    { day: t("Fr", "Fri"), table: 37, bill: 19, entrance: 8, clicks: 11 },
    { day: t("Sa", "Sat"), table: 49, bill: 26, entrance: 11, clicks: 16 },
    { day: t("So", "Sun"), table: 32, bill: 18, entrance: 7, clicks: 10 }
  ];
  const sunday = week[6];
  for (const placement of ["table", "bill"]) {
    if (visit.has(placement)) sunday[placement]++;
  }
  if (visit.has("click")) sunday.clicks++;
  const visitScans = Number(visit.has("table")) + Number(visit.has("bill"));
  const dailyScans = week.map(day => day.table + day.bill + day.entrance);
  const sum = key => week.reduce((total, day) => total + day[key], 0);
  const reviews = [
    { day: 0, rating: 5, note: t("Die Suppe mit frischem Brot war genau richtig für die Mittagspause.", "Soup and fresh bread made a lovely lunch break.") },
    { day: 1, rating: 4, note: t("Guter Kaffee. Am Fenster war es am Nachmittag etwas kühl.", "Good coffee. The window seat was a little chilly in the afternoon.") },
    { day: 2, rating: 5, note: t("Die Kräuter zum Lachs waren richtig gut.", "Loved the herbs with the salmon.") },
    { day: 3, rating: 4, note: t("Die englische Karte war für unseren Besuch sehr praktisch.", "The English menu was handy for our visitors.") },
    { day: 4, rating: 5, note: t("Die Marktplatte hat für uns zwei als Vorspeise gereicht.", "The market plate was just right as a starter for two.") },
    { day: 5, rating: 3, note: t("Der Kuchen war gut, aber am Samstag mussten wir lange auf den Kaffee warten.", "Lovely cake, though the coffee took a while on Saturday.") },
    { day: 5, rating: 5, note: t("Trotz vollem Haus hat das Team einen Platz für uns gefunden.", "The team found us a table even on a busy evening.") },
    { day: 6, rating: 5, note: t("Für die Panna cotta mit Erdbeeren komme ich wieder.", "I’d come back for the strawberry panna cotta.") }
  ];
  if (submittedReview) reviews.push({ ...submittedReview, day: 6, own: true });
  const scans = dailyScans.reduce((total, value) => total + value, 0);
  function show(index) {
    panel = index;
    [...nav.children].forEach((el, i) => el.setAttribute("aria-pressed", i === index));
    if (index === 0) {
      report.innerHTML = '<h4>' + t("Scans in der Demowoche", "Scans this demo week") + "</h4>" +
        sparkline(dailyScans, "#48745c") +
        '<div class="daily-counts">' + week.map((day, i) => '<span>' + day.day + '<b>' + dailyScans[i] + '</b></span>').join("") + '</div>' +
        '<div class="metrics"><p><b>' + scans + '</b>Scans</p><p><b>' + sum("clicks") + '</b>' + t("Klicks zu Google", "Google review clicks") + "</p></div>" +
        '<p class="report-note">' + t("Dein Besuch am Sonntag", "Your Sunday visit") + ' · ' + visitScans + ' Scans · ' +
        (visit.has("click") ? 1 : 0) + ' ' + t("Klick zu Google", "Google review click") + '</p>';
    } else if (index === 1) {
      report.innerHTML = '<h4>' + t("Scans nach Platzierung · Demowoche", "Weekly scans by placement") + "</h4>" +
        '<div class="bar-chart">' + barChart([
          { label: steps[1].label, value: sum("table") },
          { label: steps[3].label, value: sum("bill") },
          { label: t("Eingang", "Entrance"), value: sum("entrance") }
        ]) + "</div>";
    } else {
      const distribution = [5, 4, 3, 2, 1].map(stars => ({
        label: stars + "★",
        value: reviews.filter(review => review.rating === stars).length
      }));
      report.innerHTML = '<h4>' + reviews.length + ' ' + t("Bewertungen in der Demowoche", "reviews this demo week") + "</h4>" +
        '<div class="bar-chart">' + barChart(distribution) + '</div>';
      const recent = document.createElement("details");
      recent.className = "recent-reviews";
      const summary = document.createElement("summary");
      summary.textContent = t("Frühere Beispielbewertungen", "Earlier sample reviews");
      recent.append(summary);
      for (const review of reviews.slice().reverse()) {
        const entry = document.createElement("div");
        entry.className = "review-entry";
        const heading = document.createElement("strong");
        heading.textContent = (review.own ? t("Deine Demo-Rezension", "Your demo review") : week[review.day].day) + " · " + review.rating + "/5";
        const quote = document.createElement("blockquote");
        quote.textContent = review.note;
        entry.append(heading, quote);
        (review.own ? report : recent).append(entry);
      }
      report.append(recent);
    }
  }
  tabs.forEach((name, i) => nav.append(button(name, () => {
    observe(["overview", "placements", "reviews"][i]);
    show(i);
  })));
  show(panel);
  stage.append(card);
}

function render() {
  const step = steps[current];
  stage.replaceChildren();
  controls.replaceChildren();
  stage.className = "stage scene-" + current;
  stage.setAttribute("aria-label", step.label);
  byId("chapter-meta").textContent = (current < 6 ? t("Gast", "Guest") : t("Café-Team", "Owner")) + "  /  " + String(current + 1).padStart(2, "0") + " — 08";
  byId("chapter-title").textContent = step.title;
  byId("description").textContent = step.copy;
  const clock = document.createElement("span");
  clock.className = "clock";
  clock.textContent = step.time;
  stage.append(clock);
  if (current === 0) {
    const sign = document.createElement("div");
    sign.className = "sign";
    sign.innerHTML = '<span>Café &amp; Restaurant</span><strong>Linden</strong><i>Am Markt</i>';
    stage.append(sign);
  } else if (current === 1 || current === 3) paper(current === 3);
  else if (current === 2 || current === 4) phone(current === 4);
  else if (current === 5) review();
  else if (current === 6) {
    login();
    if (submittedReview) {
      const confirmation = document.createElement("p");
      confirmation.className = "confirmation";
      confirmation.textContent = t("✓ Demo-Bewertung gespeichert", "✓ Demo review saved");
      controls.append(confirmation);
    }
  } else dashboard();
  if (current !== 5 && current !== 6) {
    const act = current === 1 || current === 3 ? scan : current === 7 ? () => go(0, "replay") : advance;
    controls.append(button(step.action, act, "btn primary"));
  }
  if (current > 0) controls.append(button(t("Zurück", "Back"), () => go(current - 1, "back"), "back"));
  renderSteps();
}
render();
observe("enter");
