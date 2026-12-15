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
let visited = current;
let rating = 5;
let note = "";
let submittedReview = null;
let scanTimer;
let panel = 0;

document.documentElement.lang = english ? "en" : "de";
document.title = t("Ein Abend im Linden · Karte", "An evening at Linden · Karte");
byId("home").href = byId("exit").href = home;
byId("exit").textContent = t("Zur Business-Seite", "Back to business page");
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

function advance() {
  go(current + 1);
}

function go(index) {
  clearTimeout(scanTimer);
  if (index === 0 && current === 7) {
    visited = 0;
    submittedReview = null;
    rating = 5;
    note = "";
    panel = 0;
    history.replaceState(null, "", location.pathname + location.search);
  }
  current = index;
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
    const jump = button(step.label, () => go(index));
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
  if (current === 4 && event.origin === location.origin && event.source === frame?.contentWindow && event.data === "karte-demo-review") advance();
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
  submit.className = "primary";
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
  card.append(button(steps[current].action, advance, "primary"));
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
    const width = Math.max(8, Math.round((row.value / max) * 100));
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
  const evening = [2, 4, 6, 9, 11, 14, 12, 10, 8, 5, 3, 2];
  function show(index) {
    panel = index;
    [...nav.children].forEach((el, i) => el.setAttribute("aria-pressed", i === index));
    if (index === 0) {
      report.innerHTML = '<h4>' + t("Scans heute Abend", "Scans this evening") + "</h4>" +
        sparkline(evening, "#48745c") +
        '<div class="metrics"><p><b>2</b>Scans</p><p><b>1</b>' + t("Klick zu Google", "Google review click") + "</p></div>" +
        '<p class="report-note">' + t("19:12 · Speisekarte geöffnet", "19:12 · Menu opened") + "<br>" +
        t("20:36 · Google-Bewertung geöffnet", "20:36 · Google review opened") + "</p>";
    } else if (index === 1) {
      report.innerHTML = '<h4>' + t("Scans nach Platzierung", "Scans by placement") + "</h4>" +
        '<div class="bar-chart">' + barChart([
          { label: steps[1].label, value: 14 },
          { label: steps[3].label, value: 9 },
          { label: t("Eingang", "Entrance"), value: 5 }
        ]) + "</div>";
    } else if (!submittedReview) {
      report.innerHTML = '<h4>' + t("Noch keine Demo-Rezension", "No demo review yet") + "</h4>" +
        '<p class="report-note">' + t("Gehe einen Schritt zurück und gib eine Bewertung ab.", "Go back one step and submit a review.") + "</p>";
    } else {
      const distribution = [5, 4, 3, 2, 1].map(stars => ({
        label: stars + "★",
        value: stars === submittedReview.rating ? 1 : 0
      }));
      report.innerHTML = '<h4>' + t("Deine Demo-Rezension", "Your demo review") + "</h4>" +
        '<div class="bar-chart">' + barChart(distribution) + "</div>";
      const score = document.createElement("b");
      score.textContent = "★".repeat(submittedReview.rating) + "☆".repeat(5 - submittedReview.rating);
      score.setAttribute("aria-label", submittedReview.rating + " / 5");
      const quote = document.createElement("blockquote");
      quote.textContent = submittedReview.note;
      report.append(score, quote);
    }
  }
  tabs.forEach((name, i) => nav.append(button(name, () => show(i))));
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
    const act = current === 1 || current === 3 ? scan : current === 7 ? () => go(0) : advance;
    controls.append(button(step.action, act, "primary"));
  }
  if (current > 0) controls.append(button(t("Zurück", "Back"), () => go(current - 1), "back"));
  renderSteps();
}
render();
