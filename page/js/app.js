// Guest page. Brand content lives in brands/<id>.js.
// Linden: ?brand=cafe&entry=menu  (table) or &entry=review (bill)
// Add &lang=en for English, when the brand defines locales.en.
// Add &at=10:00 or &at=19:30 to preview the clock when the brand allows it.
// Print sheet: ?brand=cafe&print=cards

const DEFAULT_BRAND = "cafe";
const WEEKDAY_INDEX = { Sun: 0, Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6 };

const app = document.querySelector("#app");
const params = new URLSearchParams(window.location.search);
const brandId = (params.get("brand") || DEFAULT_BRAND).toLowerCase();
const entry = params.get("entry") === "review" ? "review" : "menu";

boot();

function boot() {
  if (!/^[a-z0-9-]+$/.test(brandId)) {
    showError("This brand id is not valid.");
    return;
  }

  const script = document.createElement("script");
  script.src = `brands/${brandId}.js?v=2`;
  script.onload = () => {
    if (!window.BRAND || window.BRAND.id !== brandId) {
      showError("The brand file did not load.");
      return;
    }
    render(window.BRAND, entry);
  };
  script.onerror = () => showError("No brand file was found for this link.");
  document.head.appendChild(script);
}

function render(source, mode) {
  const openGroups = [...document.querySelectorAll(".group-toggle[aria-expanded='true']")]
    .map((button) => button.closest(".group"))
    .filter(Boolean)
    .map((group) => group.dataset.groupId)
    .filter(Boolean);
  const lang = resolveLang(source);
  const brand = applyApprovedTranslations(localize(source, lang), lang);
  const ui = brand.ui || {};
  document.documentElement.lang = ui.lang || lang;
  document.title = [brand.name, brand.place].filter(Boolean).join(" ");
  const theme = document.querySelector('meta[name="theme-color"]');
  if (theme && brand.colors) {
    const themeColor = brand.layout === "dining" ? brand.colors.paper : brand.colors.accentStrong;
    if (themeColor) theme.setAttribute("content", themeColor);
  }
  applyColors(brand.colors || {});
  const printing = params.get("print") === "cards";
  document.body.classList.toggle("is-dining", brand.layout === "dining" && !printing);
  document.body.classList.toggle("is-print", printing);
  app.classList.toggle("dining", brand.layout === "dining" && !printing);
  app.classList.toggle("print-mode", printing);

  if (printing) {
    if (theme) theme.setAttribute("content", "#f4f1ec");
    loadScript("js/qrcode.js", () => renderPrintCards(brand, ui));
    return;
  }

  const now = resolveNow(brand);
  if (typeof resolveServiceMenu === "function") {
    brand.menuGroups = resolveServiceMenu(brand, now);
  }
  const clock = clockInBerlin(now);
  const openBlock = matchingWindow(brand.hours || [], clock.day, clock.minutes);
  const upcomingOpen = openBlock ? null : nextWindow(brand.hours || [], clock.day, clock.minutes);
  const noticeState = pickNotice(brand.notices || [], clock.day, clock.minutes);

  if (brand.layout === "dining") {
    renderDining(brand, ui, mode, openBlock, upcomingOpen, now, lang, availableLangs(source), noticeState);
    watchPage(brand, mode, lang);
    restoreOpenGroups(openGroups);
    return;
  }

  app.replaceChildren();

  app.append(renderMasthead(brand, ui, openBlock, upcomingOpen, now, lang, availableLangs(source)));

  if (mode === "review" && brand.reviewIntro) {
    app.append(renderIntro(brand.reviewIntro));
  }

  if (mode === "menu" && noticeState) {
    app.append(renderNotice(noticeState, ui));
  }

  if (mode === "menu") {
    const menus = renderMenus(brand, ui, false);
    if (menus) app.append(menus);
    const dishes = renderDishGroups(brand, ui);
    if (dishes) app.append(dishes);
  }

  const actions = renderActions(brand, mode);
  if (actions) app.append(actions);
  const assist = renderAssist(brand, mode, openBlock, lang);
  if (assist) app.append(assist);
  const rating = renderRatingChoice(brand, mode, lang);
  if (rating) app.append(rating);

  if (mode === "review") {
    const menus = renderMenus(brand, ui, true);
    if (menus) app.append(menus);
  }

  if (mode === "review" && noticeState) {
    app.append(renderNotice(noticeState, ui));
  }

  const hours = renderHours(brand, ui);
  if (hours) app.append(hours);

  const about = renderAbout(brand, ui);
  if (about) app.append(about);

  const footer = renderFooter(brand, ui, mode, now);
  if (footer) app.append(footer);
  watchPage(brand, mode, lang);
}

function renderMasthead(brand, ui, openBlock, upcomingOpen, now, lang, langs) {
  const header = el("header", "masthead");
  const top = el("div", "mast-top");
  if (brand.kicker) top.append(el("p", "brand-kicker", brand.kicker));
  const languageSwitch = renderLanguages(brand, ui, lang, langs);
  if (languageSwitch) top.append(languageSwitch);
  if (top.childNodes.length) header.append(top);

  const title = el("h1", "wordmark", brand.wordmark || brand.name || "Karte");
  header.append(title);

  if (brand.slogan) header.append(el("p", "slogan", brand.slogan));
  if (brand.place) header.append(el("p", "place", brand.place));

  const directions = safeUrl(brand.directionsUrl);
  if (brand.address) {
    if (directions) {
      const link = el("a", "address", brand.address);
      link.href = directions;
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      link.setAttribute("data-track", "directions");
      header.append(link);
    } else {
      header.append(el("p", "address", brand.address));
    }
  }

  const status = el("p", openBlock ? "status is-open" : "status");
  const dot = el("i");
  dot.setAttribute("aria-hidden", "true");
  status.append(dot);
  status.append(document.createTextNode(statusLabel(ui, openBlock, upcomingOpen)));
  header.append(status);

  if (brand.allowTimePreview && params.get("at")) {
    header.append(el("p", "preview-clock", `${ui.clockPreview || "Preview"} ${formatClock(now)}`));
  }

  return header;
}

function renderLanguages(brand, ui, lang, langs) {
  if (!langs || langs.length < 2) return null;
  const nav = el("nav", "langs");
  nav.setAttribute("aria-label", ui.languageLabel || "Language");
  langs.forEach((code) => {
    const link = el("a", "", code.toUpperCase());
    const next = new URLSearchParams(window.location.search);
    next.set("brand", brand.id);
    next.set("lang", code);
    link.href = `?${next.toString()}`;
    link.hreflang = code;
    link.lang = code;
    if (code === lang) link.setAttribute("aria-current", "true");
    nav.append(link);
  });
  return nav;
}

function resolveLang(brand) {
  const available = availableLangs(brand);
  const requested = (params.get("lang") || "").toLowerCase();
  if (available.includes(requested)) return requested;
  return available[0];
}

function availableLangs(brand) {
  const base = (brand.ui && brand.ui.lang) || "de";
  const extra = Object.keys(brand.locales || {}).filter((code) => /^[a-z]{2}$/.test(code));
  return [base, ...extra.filter((code) => code !== base)];
}

function localize(brand, lang) {
  const base = (brand.ui && brand.ui.lang) || "de";
  const locale = lang === base ? null : brand.locales && brand.locales[lang];
  if (!locale) return { ...brand, baseLang: base };

  const next = {
    ...brand,
    baseLang: base,
    ui: { ...brand.ui, ...(locale.ui || {}), lang },
  };
  ["about", "sampleNote", "slogan", "kicker", "place", "address", "name", "wordmark", "headline", "lede"].forEach((key) => {
    if (locale[key]) next[key] = locale[key];
  });
  if (locale.heroAlt && brand.hero) next.hero = { ...brand.hero, alt: locale.heroAlt };
  if (locale.highlights) {
    next.highlights = (brand.highlights || []).map((item, index) => ({
      ...item,
      ...(locale.highlights[index] || {}),
      src: item.src,
      group: item.group,
    }));
  }
  if (locale.menuGroups) {
    next.menuGroups = (brand.menuGroups || []).map((group, index) => {
      const copy =
        (group.id && locale.menuGroups.find((row) => row && row.id === group.id)) ||
        locale.menuGroups[index] ||
        {};
      return {
        ...group,
        title: copy.title || group.title,
        note: copy.note ?? group.note,
        items: (group.items || []).map((item, itemIndex) => {
          const itemCopy =
            (item.id && copy.items && copy.items.find((row) => row && row.id === item.id)) ||
            (copy.items && copy.items[itemIndex]) ||
            {};
          return approvedPassport({
            ...item,
            name: itemCopy.name || item.name,
            detail: itemCopy.detail ?? item.detail,
          }, lang);
        }),
      };
    });
  }
  if (locale.reviewIntro) next.reviewIntro = { ...brand.reviewIntro, ...locale.reviewIntro };
  if (locale.facts) next.facts = locale.facts.slice();
  if (locale.actions) {
    next.actions = (brand.actions || []).map((action) => {
      const copy = locale.actions[action.id] || {};
      return { ...action, label: copy.label || action.label, hint: copy.hint ?? action.hint };
    });
  }
  if (locale.hours) {
    next.hours = (brand.hours || []).map((row, index) => ({
      ...row,
      label: (locale.hours[index] && locale.hours[index].label) || row.label,
    }));
  }
  if (locale.notices) {
    next.notices = (brand.notices || []).map((notice, index) => ({
      ...notice,
      ...(locale.notices[index] || {}),
      days: notice.days,
      start: notice.start,
      end: notice.end,
    }));
  }
  if (locale.menus) {
    next.menus = (brand.menus || []).map((item, index) => {
      const copy = locale.menus[index] || {};
      return {
        ...item,
        title: copy.title || item.title,
        detail: copy.detail ?? item.detail,
        pin: copy.pin ?? item.pin,
      };
    });
  }
  if (Number.isInteger(locale.menuLead) && next.menus[locale.menuLead]) {
    const menus = next.menus.slice();
    const [lead] = menus.splice(locale.menuLead, 1);
    menus.unshift({ ...lead, pin: true });
    next.menus = menus;
  }
  if (locale.links) {
    next.links = (brand.links || []).map((item, index) => ({
      ...item,
      label: (locale.links[index] && locale.links[index].label) || item.label,
    }));
  }
  return next;
}

function renderIntro(copy) {
  const block = el("section", "intro");
  if (copy.title) block.append(el("h2", "", copy.title));
  if (copy.text) block.append(el("p", "", copy.text));
  return block;
}

function applyApprovedTranslations(brand, lang) {
  return {
    ...brand,
    menuGroups: (brand.menuGroups || []).map((group) => ({
      ...group,
      items: (group.items || []).map((item) => approvedPassport(item, lang)),
    })),
  };
}

function approvedPassport(item, lang) {
  const translation = item.passport && item.passport.translations && item.passport.translations[lang];
  if (!translation || translation.approved !== true) return item;
  return { ...item, name: translation.name || item.name, detail: translation.detail ?? item.detail };
}

function passportLine(item, lang) {
  const passport = item.passport;
  if (!passport) return "";
  const en = lang === "en";
  const labels = { gluten: "Gluten", milk: en ? "Milk" : "Milch", nuts: en ? "Nuts" : "Nüsse", vegan: "Vegan" };
  const rows = [];
  const allergens = passport.allergens || {};
  const keys = Object.keys(allergens);
  if (!keys.length) rows.push(en ? "Allergens: not confirmed" : "Allergene: nicht bestätigt");
  for (const key of keys) {
    const state = allergens[key];
    const label = labels[key] || key;
    if (state === "contains") rows.push(en ? `Contains ${label.toLowerCase()}` : `Enthält ${label}`);
    else if (state === "absent") rows.push(en ? `${label}: confirmed absent` : `${label}: bestätigt nicht enthalten`);
    else rows.push(en ? `${label}: not confirmed` : `${label}: nicht bestätigt`);
  }
  const diet = passport.diet || {};
  for (const key of Object.keys(diet)) {
    const state = diet[key];
    const label = labels[key] || key;
    if (state === "yes") rows.push(label);
    else if (state === "no") rows.push(en ? `${label}: confirmed no` : `${label}: bestätigt nein`);
    else rows.push(en ? `${label}: not confirmed` : `${label}: nicht bestätigt`);
  }
  const origin = visibleOrigin(passport.origin);
  if (origin) rows.push(origin);
  return rows.join(" · ");
}

function visibleOrigin(origin) {
  if (!origin || origin.approved !== true || !origin.expires) return "";
  const today = new Date().toISOString().slice(0, 10);
  if (origin.expires < today) return "";
  const supplier = origin.supplier || "";
  const place = origin.place || "";
  if (!supplier && !place) return "";
  return [supplier, place, origin.expires].filter(Boolean).join(" · ");
}

function renderDishGroups(brand, ui) {
  const groups = (brand.menuGroups || []).filter(
    (group) => group && (group.items || []).some((item) => item && item.name)
  );
  if (!groups.length) return null;
  const section = el("section", "dish-groups");
  section.id = "menu-dishes";
  const title = ui.menuTitle || ui.menus || (ui.lang === "en" ? "Menu" : ui.lang === "ka" ? "მენიუ" : "Speisekarte");
  section.append(el("h2", "section-label", title));
  groups.forEach((group) => {
    section.append(el("h3", "", group.title || ""));
    if (group.note) section.append(el("p", "note", group.note));
    (group.items || []).forEach((item) => {
      if (!item || !item.name) return;
      const row = el("div", "dish-row");
      if (item.id) row.dataset.itemId = item.id;
      const copy = el("div");
      copy.append(el("strong", "", item.name));
      if (item.detail) copy.append(el("small", "", item.detail));
      const passport = passportLine(item, ui.lang === "en" ? "en" : "de");
      if (passport) copy.append(el("small", "passport", passport));
      row.append(copy);
      if (item.available === false) {
        row.classList.add("sold-out");
        copy.append(el("small", "sold-out-label", ui.lang === "en" ? "Sold out" : ui.lang === "ka" ? "ამოწურულია" : "Ausverkauft"));
      }
      if (item.price) row.append(el("b", "", item.price));
      section.append(row);
    });
  });
  return section;
}

function renderNotice(state, ui) {
  const { notice, upcoming } = state;
  const block = el("section", "notice");
  const eyebrow = upcoming ? ui.next || "Next" : notice.eyebrow || ui.now || "Now";
  block.append(el("p", "eyebrow", eyebrow));
  block.append(el("h2", "", notice.title || ""));
  if (notice.price) block.append(el("p", "price", notice.price));
  if (notice.when) block.append(el("p", "when", notice.when));
  if (notice.note) block.append(el("p", "note", notice.note));
  return block;
}

function renderMenus(brand, ui, collapsed) {
  const menus = (brand.menus || []).filter((item) => safeUrl(item.href));
  if (!menus.length) return null;

  if (collapsed) {
    const details = el("details", "more");
    const summary = el("summary");
    summary.append(document.createTextNode(ui.menus || "Menus"));
    details.append(summary);
    const stack = el("div", "stack");
    menus.forEach((item) => stack.append(renderMenuLink(item, ui, false)));
    details.append(stack);
    return details;
  }

  const pinned = menus.filter((item) => item.pin);
  const rest = menus.filter((item) => !item.pin);
  const visible = pinned.length ? pinned : menus.slice(0, 1);
  const hidden = pinned.length ? rest : menus.slice(1);
  const wrap = el("div", "stack");
  visible.forEach((item, index) => wrap.append(renderMenuLink(item, ui, index === 0)));

  if (hidden.length) {
    const details = el("details", "more");
    const summary = el("summary");
    summary.append(document.createTextNode(ui.moreMenus || "More"));
    details.append(summary);
    const stack = el("div", "stack");
    hidden.forEach((item) => stack.append(renderMenuLink(item, ui, false)));
    details.append(stack);
    wrap.append(details);
  }

  return wrap;
}

function renderMenuLink(item, ui, featured) {
  const link = el("a", featured ? "menu-link featured" : "menu-link");
  link.href = safeUrl(item.href);
  link.target = "_blank";
  link.rel = "noopener noreferrer";
  link.setAttribute("data-track", "menu");
  const text = el("span");
  text.append(el("strong", "", item.title || "Menu"));
  if (item.detail) text.append(el("small", "", item.detail));
  link.append(text);
  link.append(el("span", "tag", item.tag || ui.pdf || "PDF"));
  return link;
}

function renderActions(brand, mode) {
  const actions = orderActions(
    (brand.actions || []).filter((item) => safeUrl(item.href)),
    mode
  );
  if (!actions.length) return null;
  const stack = el("div", "stack");
  let quiet = [];

  const flushQuiet = () => {
    if (!quiet.length) return;
    const row = el("div", quiet.length > 1 ? "pair" : "stack");
    quiet.forEach((action) => row.append(renderAction(action, "quiet")));
    stack.append(row);
    quiet = [];
  };

  actions.forEach((action) => {
    const tone = actionTone(action, mode);
    if (tone === "quiet") {
      quiet.push(action);
      return;
    }
    flushQuiet();
    stack.append(renderAction(action, tone));
  });
  flushQuiet();

  return stack;
}

/** Bill entry leads with Google review; table/menu entry keeps it after other actions. */
function orderActions(actions, mode) {
  const review = [];
  const rest = [];
  actions.forEach((action) => {
    if (action.id === "review") review.push(action);
    else rest.push(action);
  });
  return mode === "review" ? review.concat(rest) : rest.concat(review);
}

function renderAction(action, tone) {
  const link = el("a", `action ${tone}`);
  link.href = safeUrl(action.href);
  if (!link.href.startsWith("tel:") && !link.href.startsWith("mailto:")) {
    link.target = "_blank";
    link.rel = "noopener noreferrer";
  }
  link.setAttribute("data-track", action.id || "link");
  const text = el("span");
  text.append(el("strong", "", action.label || ""));
  if (action.hint) text.append(el("small", "", action.hint));
  link.append(text);
  return link;
}

function actionTone(action, mode) {
  if (action.id === "review") return mode === "review" ? "primary" : "secondary";
  if (action.id === "reserve" || action.id === "message") {
    return mode === "review" ? "secondary" : "quiet";
  }
  return "quiet";
}

function renderHours(brand, ui) {
  const rows = brand.hours || [];
  if (!rows.length) return null;
  const section = el("section", "panel");
  section.append(el("h2", "section-label", ui.hours || "Hours"));
  const list = el("ul", "hours");
  rows.forEach((row) => {
    const item = el("li");
    item.append(el("span", "", row.label || ""));
    item.append(el("span", "", `${formatHM(toMinutes(row.open))}–${formatHM(toMinutes(row.close))}`));
    list.append(item);
  });
  section.append(list);
  return section;
}

function renderAbout(brand, ui) {
  const facts = brand.facts || [];
  const links = (brand.links || []).filter((item) => safeUrl(item.href));
  if (!brand.about && !facts.length && !links.length) return null;

  const section = el("section", "panel about");
  section.append(el("h2", "section-label", ui.about || "About"));
  if (brand.about) section.append(el("p", "", brand.about));

  if (facts.length) {
    const list = el("ul", "facts");
    facts.forEach((fact) => list.append(el("li", "", fact)));
    section.append(list);
  }

  if (links.length) {
    const row = el("div", "links");
    links.forEach((item) => {
      const link = el("a", "", item.label || "Link");
      link.href = safeUrl(item.href);
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      link.setAttribute("data-track", "link");
      row.append(link);
    });
    section.append(row);
  }

  return section;
}

function renderFooter(brand, ui, mode) {
  const footer = el("footer");
  if (brand.sampleNote) footer.append(el("p", "fineprint", brand.sampleNote));
  const website = placeLink(brand, ui);
  if (website) footer.append(website);

  if (brand.showEntrySwitch) {
    const nav = el("nav", "switch");
    nav.append(switchLink(brand, ui.tableCard || "Table", "menu", mode));
    nav.append(switchLink(brand, ui.billCard || "Bill", "review", mode));
    footer.append(nav);
    footer.append(printLink(brand, ui));
    footer.append(activityLink(ui));
  }

  return footer.childNodes.length ? footer : null;
}

function placeLink(brand, ui) {
  if (!brand.id || !/^[a-z0-9-]+$/.test(brand.id)) return null;
  const lang = document.documentElement.lang || brand.baseLang || "de";
  const base = brand.baseLang || "de";
  const row = el("p", "demo-tools");
  const link = el("a", "", ui.publicSite || (lang === "en" ? "Website" : "Webseite"));
  link.href = lang === base ? `places/${brand.id}/` : `places/${brand.id}/${lang}/`;
  row.append(link);
  return row;
}

function switchLink(brand, label, mode, current) {
  const link = el("a", "", label);
  const next = new URLSearchParams(window.location.search);
  next.set("brand", brand.id);
  next.set("entry", mode);
  next.delete("print");
  link.href = `?${next.toString()}`;
  if (mode === current) link.setAttribute("aria-current", "page");
  return link;
}

function printLink(brand, ui) {
  const row = el("p", "demo-tools");
  const link = el("a", "", ui.printCards || "Druckkarten");
  const next = new URLSearchParams(window.location.search);
  next.set("brand", brand.id);
  next.set("print", "cards");
  next.delete("entry");
  next.delete("at");
  link.href = `?${next.toString()}`;
  row.append(link);
  return row;
}

function activityLink(ui) {
  const row = el("p", "demo-tools");
  const link = el("a", "", ui.activity || "Aktivität");
  link.href = `/analytics?brand=${encodeURIComponent(brandId)}`;
  row.append(link);
  return row;
}

function renderPrintCards(brand, ui) {
  app.replaceChildren();
  const page = el("div", "print-page");
  const bar = el("header", "print-bar");
  const copy = el("div", "print-copy");
  copy.append(el("p", "print-title", ui.printTitle || "Zwei Karten für den Tresen"));
  copy.append(el("p", "print-hint", ui.printHint || "Im Druckdialog 100 % wählen."));
  bar.append(copy);
  const actions = el("div", "print-actions");
  const back = el("a", "print-back", ui.printBack || "Zur Seite");
  const backParams = new URLSearchParams(window.location.search);
  backParams.delete("print");
  backParams.set("brand", brand.id);
  back.href = `?${backParams.toString()}`;
  const button = el("button", "print-go", ui.printAction || "Drucken");
  button.type = "button";
  button.addEventListener("click", () => window.print());
  actions.append(back, button);
  bar.append(actions);
  page.append(bar);

  const papers = el("div", "print-papers");
  papers.append(printPaper(brand, ui, "menu"));
  papers.append(printPaper(brand, ui, "review"));
  page.append(papers);
  app.append(page);
}

function printPaper(brand, ui, mode) {
  const bill = mode === "review";
  const paper = el("section", bill ? "paper paper-bill" : "paper paper-table");
  paper.append(el("p", "paper-label", bill ? ui.billPaper || "Rechnung" : ui.tablePaper || "Tisch"));
  const sheet = el("div", "print-sheet");
  const count = bill ? 9 : 4;
  for (let i = 0; i < count; i += 1) sheet.append(counterCard(brand, ui, mode, i > 0));
  paper.append(sheet);
  return paper;
}

function counterCard(brand, ui, mode, copy) {
  const review = mode === "review";
  const card = el("article", "counter-card" + (review ? " is-pocket" : "") + (copy ? " is-copy" : ""));
  const body = el("div", "card-body");
  if (review) {
    body.append(el("p", "card-name", brand.wordmark || brand.name || ""));
  } else {
    const photo = el("div", "card-photo");
    if (brand.hero && brand.hero.src) {
      const image = el("img");
      image.src = brand.hero.src;
      image.alt = "";
      photo.append(image);
    }
    photo.append(el("p", "card-name", brand.wordmark || brand.name || ""));
    card.append(photo);
    body.append(el("h1", "card-headline", brand.headline || brand.name || ""));
  }
  body.append(
    el(
      "p",
      "card-line",
      review ? ui.billInstruction || "Bewertung auf dem Handy" : ui.tableInstruction || "Menü auf dem Handy"
    )
  );
  const url = cardUrl(brand, mode);
  const frame = el("div", "qr-frame");
  frame.dataset.url = url;
  frame.insertAdjacentHTML("beforeend", qrSvg(url));
  const svg = frame.querySelector("svg");
  if (svg) svg.setAttribute("role", "img");
  body.append(frame);
  card.append(body);
  return card;
}

function cardUrl(brand, mode) {
  const url = new URL(window.location.href);
  const next = new URLSearchParams();
  next.set("brand", brand.id);
  next.set("entry", mode);
  const lang = params.get("lang");
  if (lang) next.set("lang", lang);
  url.search = next.toString();
  url.hash = "";
  return url.href;
}

function qrSvg(text) {
  const qr = qrcode(0, "Q");
  qr.addData(text);
  qr.make();
  return qr.createSvgTag({ cellSize: 2, margin: 8, scalable: true });
}

function loadScript(src, done) {
  if (typeof qrcode === "function") {
    done();
    return;
  }
  const script = document.createElement("script");
  script.src = src;
  script.onload = done;
  script.onerror = () => showError("The print sheet could not be prepared.");
  document.body.appendChild(script);
}

function statusLabel(ui, openBlock, upcoming) {
  if (openBlock) {
    return `${ui.open || "Open"} · ${ui.until || "until"} ${formatHM(toMinutes(openBlock.close))}`;
  }
  if (!upcoming) return ui.closed || "Closed";
  const clock = formatHM(upcoming.open);
  if (upcoming.inDays === 0) return `${ui.closed || "Closed"} · ${ui.opens || "opens"} ${ui.at || "at"} ${clock}`;
  if (upcoming.inDays === 1) {
    return `${ui.closed || "Closed"} · ${ui.opens || "opens"} ${ui.tomorrow || "tomorrow"} ${ui.at || "at"} ${clock}`;
  }
  const dayName = (ui.weekdays || [])[upcoming.day] || "";
  return `${ui.closed || "Closed"} · ${ui.opens || "opens"} ${dayName} ${ui.at || "at"} ${clock}`;
}

function pickNotice(notices, day, mins) {
  const active = notices.filter((notice) => windowMatches(notice, day, mins));
  if (active.length) {
    active.sort((a, b) => toMinutes(b.start) - toMinutes(a.start));
    return { notice: active[0], upcoming: false };
  }
  for (let add = 0; add < 8; add += 1) {
    const candidateDay = (day + add) % 7;
    const upcoming = notices
      .filter((notice) => (notice.days || []).includes(candidateDay))
      .filter((notice) => add > 0 || toMinutes(notice.start) > mins)
      .sort((a, b) => toMinutes(a.start) - toMinutes(b.start));
    if (upcoming.length) return { notice: upcoming[0], upcoming: true };
  }
  return null;
}

function matchingWindow(blocks, day, mins) {
  return blocks.find((block) => windowMatches(block, day, mins)) || null;
}

function nextWindow(blocks, day, mins) {
  for (let add = 0; add < 7; add += 1) {
    const candidateDay = (day + add) % 7;
    const openings = blocks
      .filter((block) => (block.days || []).includes(candidateDay))
      .map((block) => toMinutes(block.open))
      .filter((open) => add > 0 || open > mins)
      .sort((a, b) => a - b);
    if (openings.length) return { open: openings[0], inDays: add, day: candidateDay };
  }
  return null;
}

function windowMatches(block, day, mins) {
  const start = toMinutes(block.start || block.open);
  const end = toMinutes(block.end || block.close);
  const days = block.days || [];
  if (days.includes(day) && mins >= start && mins < Math.min(end, 1440)) return true;
  if (end > 1440) {
    const previous = (day + 6) % 7;
    if (days.includes(previous) && mins < end - 1440) return true;
  }
  return false;
}

function resolveNow(brand) {
  if (!brand.allowTimePreview) return new Date();
  const at = params.get("at");
  if (!at) return new Date();
  const clockMatch = at.match(/^(\d{2}):(\d{2})$/);
  if (clockMatch) {
    return berlinLocalToDate(berlinDateISO(new Date()), Number(clockMatch[1]), Number(clockMatch[2]));
  }
  const fullMatch = at.match(/^(\d{4}-\d{2}-\d{2})T(\d{2}):(\d{2})$/);
  if (fullMatch) return berlinLocalToDate(fullMatch[1], Number(fullMatch[2]), Number(fullMatch[3]));
  return new Date();
}

function berlinLocalToDate(isoDate, hour, minute) {
  const guess = new Date(`${isoDate}T${pad(hour)}:${pad(minute)}:00Z`);
  const firstOffset = berlinOffsetMs(guess);
  const corrected = new Date(guess.getTime() - firstOffset);
  const secondOffset = berlinOffsetMs(corrected);
  return secondOffset === firstOffset ? corrected : new Date(guess.getTime() - secondOffset);
}

function berlinOffsetMs(date) {
  const part = new Intl.DateTimeFormat("en-US", {
    timeZone: "Europe/Berlin",
    timeZoneName: "longOffset",
  })
    .formatToParts(date)
    .find((item) => item.type === "timeZoneName");
  const match = (part ? part.value : "").match(/GMT([+-])(\d{1,2})(?::(\d{2}))?/i);
  if (!match) return 0;
  const sign = match[1] === "-" ? -1 : 1;
  return sign * (Number(match[2]) * 60 + Number(match[3] || 0)) * 60 * 1000;
}

function berlinDateISO(date) {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Berlin",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(date);
}

function clockInBerlin(date) {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: "Europe/Berlin",
    weekday: "short",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(date);
  const map = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  let hour = Number(map.hour);
  if (hour === 24) hour = 0;
  return { day: WEEKDAY_INDEX[map.weekday], minutes: hour * 60 + Number(map.minute) };
}

function formatClock(date) {
  const clock = clockInBerlin(date);
  return formatHM(clock.minutes);
}

function toMinutes(value) {
  const [hour, minute] = String(value || "0:00").split(":").map(Number);
  return hour * 60 + minute;
}

function formatHM(totalMinutes) {
  const mins = ((totalMinutes % 1440) + 1440) % 1440;
  return `${Math.floor(mins / 60)}:${pad(mins % 60)}`;
}

function pad(value) {
  return String(value).padStart(2, "0");
}

function applyColors(colors) {
  const root = document.documentElement;
  const map = {
    bg: "--bg",
    paper: "--paper",
    ink: "--ink",
    muted: "--muted",
    line: "--line",
    accent: "--accent",
    accentStrong: "--accent-strong",
  };
  Object.entries(map).forEach(([key, variable]) => {
    if (colors[key]) root.style.setProperty(variable, colors[key]);
  });
}

function safeUrl(value) {
  if (typeof value !== "string" || !value.trim()) return "";
  try {
    const url = new URL(value, window.location.href);
    if (["http:", "https:", "tel:", "mailto:"].includes(url.protocol)) return url.href;
  } catch (error) {
    return "";
  }
  return "";
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text) node.textContent = text;
  return node;
}

function renderDining(brand, ui, mode, openBlock, upcomingOpen, now, lang, langs, noticeState) {
  app.replaceChildren();
  app.append(renderDiningBar(brand, ui, lang, langs));
  app.append(renderDiningHero(brand));
  app.append(renderDiningStory(brand, ui, mode, openBlock, upcomingOpen, now, noticeState));
  const assist = renderAssist(brand, mode, openBlock, lang);
  if (assist) app.append(assist);
  const rating = renderRatingChoice(brand, mode, lang);
  if (rating) app.append(rating);
  const menu = renderDiningMenu(brand, ui);
  if (menu) app.append(menu);
  const footer = renderFooter(brand, ui, mode, now);
  if (footer) {
    footer.classList.add("dining-foot");
    app.append(footer);
  }
  app.append(renderDiningDrawer(brand, ui, openBlock, upcomingOpen));
  bindDining(app);
}

function renderDiningBar(brand, ui, lang, langs) {
  const bar = el("header", "topbar");
  bar.append(el("p", "logo", brand.wordmark || brand.name || "Café"));
  const actions = el("div", "top-actions");
  const languageSwitch = renderLanguages(brand, ui, lang, langs);
  if (languageSwitch) actions.append(languageSwitch);
  const menuButton = el("button", "icon-button");
  menuButton.type = "button";
  menuButton.setAttribute("aria-expanded", "false");
  menuButton.setAttribute("aria-controls", "visit-drawer");
  menuButton.setAttribute("data-drawer-open", "");
  menuButton.setAttribute("aria-label", ui.visit || "Visit");
  const mark = el("span");
  mark.setAttribute("aria-hidden", "true");
  menuButton.append(mark);
  actions.append(menuButton);
  bar.append(actions);
  return bar;
}

function renderDiningHero(brand) {
  const hero = el("div", "hero");
  const media = el("div", "hero-media");
  const image = brand.hero || {};
  if (image.src) {
    const photo = el("img");
    photo.src = image.src;
    photo.alt = image.alt || "";
    media.append(photo);
  }
  media.append(el("div", "hero-shade"));
  hero.append(media);

  const highlights = brand.highlights || [];
  if (highlights.length) {
    const list = el("ul", "highlights");
    highlights.slice(0, 3).forEach((item) => {
      const entry = el("li");
      const button = el("button");
      button.type = "button";
      button.setAttribute("data-group", item.group || "");
      button.setAttribute("aria-label", item.title || item.alt || "Dish");
      const photo = el("img");
      photo.src = item.src;
      photo.alt = "";
      button.append(photo);
      entry.append(button);
      list.append(entry);
    });
    hero.append(list);
  }
  return hero;
}

function renderDiningStory(brand, ui, mode, openBlock, upcomingOpen, now, noticeState) {
  const story = el("section", "story");
  const status = el("p", openBlock ? "status is-open" : "status");
  const dot = el("i");
  dot.setAttribute("aria-hidden", "true");
  status.append(dot);
  status.append(document.createTextNode(statusLabel(ui, openBlock, upcomingOpen)));
  story.append(status);

  if (noticeState && noticeState.notice) {
    const chip = el("p", "chip");
    chip.append(document.createTextNode(noticeState.upcoming ? ui.next || "Next" : ui.now || "Now"));
    chip.append(el("b", "", noticeState.notice.title || ""));
    story.append(chip);
  }

  const reserve = findAction(brand, "reserve");
  const review = findAction(brand, "review");
  const cta = el("div", "cta");
  if (mode === "review" && review) {
    cta.append(diningButton(review, "primary"));
    if (reserve) cta.append(diningButton(reserve, "ghost"));
  } else {
    if (reserve) cta.append(diningButton(reserve, "primary"));
    const explore = el("a", "btn ghost");
    explore.href = "#menu";
    const label = el("span");
    label.append(el("strong", "", ui.explore || "Menu"));
    explore.append(label);
    explore.append(arrowIcon());
    cta.append(explore);
    if (review) cta.append(textLink(review, "review-link"));
  }

  const headline = el("h2", "", brand.headline || brand.name || "");
  const lede = brand.lede ? el("p", "lede", brand.lede) : null;
  if (mode === "review" && brand.reviewIntro) {
    story.append(renderIntro(brand.reviewIntro));
    story.append(cta);
    story.append(headline);
    if (lede) story.append(lede);
  } else {
    story.append(headline);
    if (lede) story.append(lede);
    story.append(cta);
  }

  if (brand.allowTimePreview && params.get("at")) {
    story.append(el("p", "preview-clock", `${ui.clockPreview || "Preview"} ${formatClock(now)}`));
  }
  return story;
}

function renderDiningMenu(brand, ui) {
  const groups = brand.menuGroups || [];
  if (!groups.length) return null;
  const section = el("section", "menu-board");
  section.id = "menu";
  const head = el("div", "menu-head");
  const ornament = el("div", "ornament");
  ornament.setAttribute("aria-hidden", "true");
  ornament.append(el("i"));
  head.append(ornament);
  head.append(el("h2", "", ui.menuTitle || "Menu"));
  if (ui.menuLede) head.append(el("p", "", ui.menuLede));
  section.append(head);

  const list = el("div", "groups");
  groups.forEach((group) => {
    const block = el("section", "group");
    block.id = group.id ? `group-${group.id}` : "";
    if (group.id) block.dataset.groupId = group.id;
    const button = el("button", "group-toggle");
    button.type = "button";
    button.setAttribute("aria-expanded", "false");
    const badge = el("span", "badge");
    badge.setAttribute("aria-hidden", "true");
    badge.append(groupIcon(group.icon));
    button.append(badge);
    const copy = el("span", "group-copy");
    copy.append(el("strong", "", group.title || ""));
    if (group.note) copy.append(el("span", "group-note", group.note));
    button.append(copy);
    button.append(chevronIcon());
    block.append(button);

    const panel = el("div", "dishes");
    panel.setAttribute("aria-hidden", "true");
    const inner = el("div", "dishes-inner");
    (group.items || []).forEach((item) => {
      const row = el("div", "dish");
      if (item.id) row.dataset.itemId = item.id;
      const text = el("div");
      text.append(el("strong", "", item.name || ""));
      if (item.detail) text.append(el("small", "", item.detail));
      const passport = passportLine(item, ui.lang === "en" ? "en" : "de");
      if (passport) text.append(el("small", "passport", passport));
      if (item.available === false) {
        row.classList.add("sold-out");
        text.append(el("small", "sold-out-label", ui.lang === "en" ? "Sold out" : ui.lang === "ka" ? "ამოწურულია" : "Ausverkauft"));
      }
      row.append(text);
      if (item.price) row.append(el("b", "", item.price));
      inner.append(row);
    });
    panel.append(inner);
    block.append(panel);
    list.append(block);
  });
  section.append(list);
  return section;
}

function renderDiningDrawer(brand, ui, openBlock, upcomingOpen) {
  const drawer = el("div", "drawer");
  drawer.id = "visit-drawer";
  const backdrop = el("button", "backdrop");
  backdrop.type = "button";
  backdrop.setAttribute("data-drawer-close", "");
  backdrop.setAttribute("aria-label", ui.close || "Close");
  drawer.append(backdrop);

  const sheet = el("div", "panel-sheet");
  sheet.setAttribute("role", "dialog");
  sheet.setAttribute("aria-modal", "true");
  sheet.setAttribute("aria-label", ui.visit || "Visit");
  const top = el("div", "panel-top");
  top.append(el("h2", "", brand.name || ""));
  const close = el("button", "icon-button close-mark", "×");
  close.type = "button";
  close.setAttribute("data-drawer-close", "");
  close.setAttribute("aria-label", ui.close || "Close");
  top.append(close);
  sheet.append(top);

  const status = el("p", openBlock ? "status is-open" : "status");
  const dot = el("i");
  dot.setAttribute("aria-hidden", "true");
  status.append(dot);
  status.append(document.createTextNode(statusLabel(ui, openBlock, upcomingOpen)));
  sheet.append(status);

  const hours = renderHours(brand, ui);
  if (hours) sheet.append(hours);

  const about = renderAbout(brand, ui);
  if (about) sheet.append(about);

  const call = findAction(brand, "call");
  if (call) {
    const row = el("div", "cta");
    row.append(diningButton(call, "ghost"));
    sheet.append(row);
  }

  drawer.append(sheet);
  return drawer;
}

function bindDining(root) {
  root.querySelectorAll("[data-drawer-open]").forEach((button) => {
    button.addEventListener("click", () => setDrawer(root, true));
  });
  root.querySelectorAll("[data-drawer-close]").forEach((button) => {
    button.addEventListener("click", () => setDrawer(root, false));
  });
  root.querySelectorAll(".group-toggle").forEach((button) => {
    button.addEventListener("click", () => toggleGroup(button));
  });
  root.querySelectorAll("[data-group]").forEach((button) => {
    button.addEventListener("click", () => openGroup(root, button.getAttribute("data-group")));
  });
  root.addEventListener("keydown", (event) => {
    if (event.key === "Escape") setDrawer(root, false);
  });
}

function setDrawer(root, open) {
  const drawer = root.querySelector(".drawer");
  const trigger = root.querySelector("[data-drawer-open]");
  if (!drawer) return;
  drawer.classList.toggle("is-open", open);
  if (trigger) trigger.setAttribute("aria-expanded", open ? "true" : "false");
  if (open) {
    const close = drawer.querySelector("[data-drawer-close].icon-button");
    if (close) close.focus();
  } else if (trigger) {
    trigger.focus();
  }
}

function restoreOpenGroups(ids) {
  for (const id of ids || []) {
    const group = document.querySelector(`.group[data-group-id="${CSS.escape(id)}"]`);
    const button = group && group.querySelector(".group-toggle");
    if (button) toggleGroup(button, true);
  }
}

function toggleGroup(button, forceOpen) {
  const open = forceOpen === true ? true : button.getAttribute("aria-expanded") !== "true" && forceOpen !== false;
  button.setAttribute("aria-expanded", open ? "true" : "false");
  const panel = button.nextElementSibling;
  if (panel) panel.setAttribute("aria-hidden", open ? "false" : "true");
}

function openGroup(root, id) {
  if (!id) return;
  const group = root.querySelector(`#group-${id}`);
  if (!group) return;
  const button = group.querySelector(".group-toggle");
  if (button) toggleGroup(button, true);
  group.scrollIntoView({ behavior: prefersReducedMotion() ? "auto" : "smooth", block: "start" });
}

function diningButton(action, tone) {
  const link = el("a", `btn ${tone}`);
  link.href = safeUrl(action.href);
  if (!link.href.startsWith("tel:") && !link.href.startsWith("mailto:")) {
    link.target = "_blank";
    link.rel = "noopener noreferrer";
  }
  link.setAttribute("data-track", action.id || "link");
  const text = el("span");
  text.append(el("strong", "", action.label || ""));
  if (action.hint) text.append(el("small", "", action.hint));
  link.append(text);
  link.append(arrowIcon());
  return link;
}

function textLink(action, className) {
  const link = el("a", className, action.label || "");
  link.href = safeUrl(action.href);
  if (!link.href.startsWith("tel:") && !link.href.startsWith("mailto:")) {
    link.target = "_blank";
    link.rel = "noopener noreferrer";
  }
  link.setAttribute("data-track", action.id || "link");
  return link;
}

function mountFavorites(brand, lang) {
  if (!window.KarteFavorites || params.get("print") === "cards") return;
  const english = lang === "en";
  const panel = el("section", "favorites");
  panel.id = "favorites";
  const state = window.KarteFavorites.read();
  if (!state || state.brandId !== brand.id) {
    panel.append(el("p", "", english ? "Save dishes on this device?" : "Gerichte auf diesem Gerät merken?"));
    const yes = el("button", "", english ? "Save dishes" : "Gerichte merken");
    yes.type = "button";
    yes.addEventListener("click", () => {
      window.KarteFavorites.optIn(brand.id);
      render(window.BRAND, entry);
    });
    const no = el("button", "", english ? "Not now" : "Nicht jetzt");
    no.type = "button";
    no.addEventListener("click", () => panel.remove());
    panel.append(yes, no);
  } else {
    panel.append(
      el("p", "", english ? "Saved on this device: " + state.items.length : "Auf diesem Gerät gemerkt: " + state.items.length)
    );
    const clear = el("button", "", english ? "Clear saved dishes" : "Gemerkte Gerichte löschen");
    clear.type = "button";
    clear.addEventListener("click", () => {
      window.KarteFavorites.clear();
      render(window.BRAND, entry);
    });
    panel.append(clear);
    document.querySelectorAll("[data-item-id]").forEach((row) => {
      const id = row.getAttribute("data-item-id");
      const saved = state.items.includes(id);
      const dishName = row.querySelector("strong") ? row.querySelector("strong").textContent : id;
      const button = el("button", "favorite-toggle", saved ? (english ? "Saved" : "Gemerkt") : english ? "Save" : "Merken");
      button.type = "button";
      button.setAttribute("aria-pressed", saved ? "true" : "false");
      button.setAttribute("aria-label", (saved ? (english ? "Saved: " : "Gemerkt: ") : english ? "Save " : "Merken ") + dishName);
      button.addEventListener("click", () => {
        window.KarteFavorites.toggle(brand.id, id);
        render(window.BRAND, entry);
      });
      row.append(button);
    });
  }
  app.append(panel);
}

function trackingChoice() {
  try {
    return localStorage.getItem("qr-tracking");
  } catch (error) {
    return "deny";
  }
}

function trackingAllowed() {
  return trackingChoice() === "allow";
}

function setTrackingChoice(value) {
  try {
    localStorage.setItem("qr-tracking", value);
  } catch (error) {
    /* Menu stays usable without storage. */
  }
}

function mountPrivacyChrome(lang) {
  if (document.body.hasAttribute("data-demo") || params.get("print") === "cards") return;
  if (!document.querySelector("#privacy-links")) {
    const links = document.createElement("p");
    links.id = "privacy-links";
    links.className = "privacy-links";
    const privacy = document.createElement("a");
    privacy.href = lang === "en" ? "/privacy?lang=en" : "/privacy";
    privacy.textContent = lang === "en" ? "Privacy" : "Datenschutz";
    const contact = document.createElement("a");
    contact.href = "/contact";
    contact.textContent = lang === "en" ? "Contact" : "Kontakt";
    links.append(privacy, document.createTextNode(" · "), contact);
    document.body.appendChild(links);
  }
  if (trackingChoice()) return;
  if (document.querySelector("#tracking-banner")) return;
  const banner = document.createElement("div");
  banner.id = "tracking-banner";
  banner.setAttribute("role", "dialog");
  banner.setAttribute("aria-label", lang === "en" ? "Optional visit tracking" : "Optionale Besuchsmessung");
  const text = document.createElement("p");
  text.textContent =
    lang === "en"
      ? "Optional anonymous visit counts help the venue. The menu works either way."
      : "Optionale anonyme Besuchszählung hilft dem Betrieb. Die Karte funktioniert in jedem Fall.";
  const allow = document.createElement("button");
  allow.type = "button";
  allow.textContent = lang === "en" ? "Allow counts" : "Zählung erlauben";
  const deny = document.createElement("button");
  deny.type = "button";
  deny.textContent = lang === "en" ? "Decline" : "Ablehnen";
  allow.addEventListener("click", () => {
    setTrackingChoice("allow");
    banner.remove();
    const brand = window.BRAND;
    if (brand) recordEvent(brand, entry, lang, "scan", "");
  });
  deny.addEventListener("click", () => {
    setTrackingChoice("deny");
    banner.remove();
  });
  banner.append(text, allow, deny);
  const sheet = document.querySelector("#app");
  const actions = sheet && sheet.querySelector(".cta, .stack");
  if (actions) actions.insertAdjacentElement("afterend", banner);
  else if (sheet) sheet.append(banner);
  else document.body.append(banner);
}

function watchPage(brand, mode, lang) {
  if (document.body.hasAttribute("data-demo")) return;
  mountFavorites(brand, lang);
  mountPrivacyChrome(lang);
  if (trackingAllowed()) recordEvent(brand, mode, lang, "scan", "");
  document.addEventListener("click", (event) => {
    const link = event.target.closest("a[data-track]");
    if (!link) return;
    recordEvent(brand, mode, lang, "click", link.getAttribute("data-track") || "");
  });
}

function recordEvent(brand, mode, lang, kind, target) {
  if (!trackingAllowed()) return;
  try {
    const payload = JSON.stringify({
      brand: brand.id,
      entry: mode,
      kind,
      target,
      lang: String(lang || "").slice(0, 2),
      device: deviceKind(),
      visitor: visitorId(),
      placementId: placementId(),
      requestId: crypto.randomUUID(),
    });
    const url = eventEndpoint();
    const blob = new Blob([payload], { type: "application/json" });
    if (url === "/api/events" && navigator.sendBeacon && navigator.sendBeacon(url, blob)) return;
    fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: payload,
      keepalive: true,
      mode: "cors",
    }).catch(() => {});
  } catch (error) {
    /* The page stays usable when analytics is down. */
  }
}

function eventEndpoint() {
  // Same-origin relative path works through the gateway (Compose :8080) and any
  // reverse proxy that exposes POST /api/events. file:// falls back to local gateway.
  if (location.protocol === "http:" || location.protocol === "https:") return "/api/events";
  return "http://127.0.0.1:8080/api/events";
}

function placementId() {
  const requested = params.get("placement") || "";
  return /^[a-z0-9]{12}$/.test(requested) ? requested : "";
}

function renderAssist(brand, mode, openBlock, lang) {
  if (document.body.hasAttribute("data-demo")) return null;
  if (mode !== "menu" || !placementId()) return null;
  const english = lang === "en";
  const box = el("section", "assist");
  box.append(el("h2", "", english ? "Ask the table" : "Am Tisch fragen"));
  if (!openBlock) {
    const call = findAction(brand, "call") || findAction(brand, "reserve");
    const phone = call && String(call.href || "").startsWith("tel:") ? call.href : "";
    box.append(
      el(
        "p",
        "assist-fallback",
        phone
          ? english
            ? "Service is closed. Call the venue if you need help."
            : "Der Service ist geschlossen. Rufen Sie den Betrieb an, wenn Sie Hilfe brauchen."
          : english
            ? "Service is closed. Please come back during opening hours."
            : "Der Service ist geschlossen. Bitte kommen Sie während der Öffnungszeiten wieder."
      )
    );
    if (phone) {
      const link = el("a", "btn secondary", english ? "Call" : "Anrufen");
      link.href = phone;
      box.append(link);
    }
    return box;
  }
  const status = el("p", "assist-status");
  status.setAttribute("aria-live", "polite");
  [
    ["bill", english ? "Ask for the bill" : "Rechnung bitte"],
    ["help", english ? "Ask for help" : "Hilfe holen"],
    ["issue", english ? "Report a private issue" : "Etwas privat melden"],
  ].forEach(([kind, label]) => {
    const button = el("button", "btn secondary", label);
    button.type = "button";
    button.addEventListener("click", () => sendAssist(brand, kind, button, status, english));
    box.append(button);
  });
  box.append(status);
  return box;
}

function sendAssist(brand, kind, button, status, english) {
  const id = placementId();
  const key = `assist:${id}:${kind}`;
  let requestId = "";
  try {
    requestId = sessionStorage.getItem(key) || "";
  } catch (error) {
    requestId = "";
  }
  if (!requestId) {
    requestId = crypto.randomUUID();
    try {
      sessionStorage.setItem(key, requestId);
    } catch (error) {
      /* The request still goes out when storage is blocked. */
    }
  }
  button.disabled = true;
  fetch("/api/assist", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ brand: brand.id, placementId: id, kind, requestId }),
  })
    .then((response) => response.json().then((body) => ({ ok: response.ok, body })))
    .then((result) => {
      if (result.body && result.body.status === "closed") {
        status.textContent = result.body.fallback || "";
        return;
      }
      if (!result.ok) {
        status.textContent = english ? "This request could not be sent." : "Die Anfrage konnte nicht gesendet werden.";
        button.disabled = false;
        return;
      }
      status.textContent = english ? "The team has this request." : "Das Team hat diese Anfrage.";
    })
    .catch(() => {
      status.textContent = english ? "This request could not be sent." : "Die Anfrage konnte nicht gesendet werden.";
      button.disabled = false;
    });
}

function renderRatingChoice(brand, mode, lang) {
  if (document.body.hasAttribute("data-demo")) return null;
  if (mode !== "review") return null;
  const review = findAction(brand, "review");
  if (!review) return null;
  const english = lang === "en";
  const box = el("section", "rating-choice");
  box.append(el("h2", "", english ? "Your rating" : "Ihre Bewertung"));
  box.append(
    el(
      "p",
      "",
      english
        ? "Every rating can open the same Google review."
        : "Jede Bewertung kann dieselbe Google-Bewertung öffnen."
    )
  );
  const row = el("div", "rating-row");
  for (let value = 1; value <= 5; value += 1) {
    const button = el("button", "btn secondary", String(value));
    button.type = "button";
    button.setAttribute("aria-label", english ? `${value} out of 5` : `${value} von 5`);
    button.addEventListener("click", () => {
      row.querySelectorAll("button").forEach((item) => item.setAttribute("aria-pressed", "false"));
      button.setAttribute("aria-pressed", "true");
    });
    row.append(button);
  }
  box.append(row);
  const link = el("a", "btn primary", review.label || (english ? "Write a Google review" : "Google-Bewertung schreiben"));
  link.href = safeUrl(review.href) || review.href;
  link.target = "_blank";
  link.rel = "noopener noreferrer";
  link.setAttribute("data-track", "review");
  box.append(link);
  return box;
}

function deviceKind() {
  const requested = params.get("device");
  if (requested === "phone" || requested === "desk") return requested;
  return window.matchMedia("(pointer: coarse)").matches ? "phone" : "desk";
}

function visitorId() {
  if (!trackingAllowed()) return "anonymous";
  const requested = params.get("visitor");
  if (requested && /^[A-Za-z0-9-]{8,64}$/.test(requested)) return requested;
  const key = "qr-visitor";
  try {
    const existing = localStorage.getItem(key);
    if (existing) return existing;
    const created = crypto.randomUUID();
    localStorage.setItem(key, created);
    return created;
  } catch (error) {
    return "anonymous";
  }
}

function findAction(brand, id) {
  return (brand.actions || []).find((action) => action.id === id && safeUrl(action.href)) || null;
}

function arrowIcon() {
  const wrap = el("span", "arrow");
  wrap.setAttribute("aria-hidden", "true");
  wrap.innerHTML =
    '<svg width="16" height="16" viewBox="0 0 16 16" fill="none"><path d="M4 12 L12 4 M6 4 H12 V10" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  return wrap;
}

function chevronIcon() {
  const wrap = el("span", "chevron");
  wrap.setAttribute("aria-hidden", "true");
  wrap.innerHTML =
    '<svg width="18" height="18" viewBox="0 0 18 18" fill="none"><path d="M4 7 L9 12 L14 7" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>';
  return wrap;
}

function groupIcon(name) {
  const paths = {
    cup: '<path d="M7 7 H17 V12 A4 4 0 0 1 13 16 H11 A4 4 0 0 1 7 12 Z" /><path d="M17 8 H19 A2 2 0 0 1 19 12 H17" /><path d="M9 19 H15" />',
    plate: '<circle cx="12" cy="12" r="7" /><circle cx="12" cy="12" r="3" />',
    glass: '<path d="M8 4 H16 L14 12 A4 4 0 0 1 10 12 Z" /><path d="M12 16 V20" /><path d="M9 20 H15" />',
    sweet: '<path d="M12 14 C8 14 7 11 9 9 C8 6 12 5 12 8 C12 5 16 6 15 9 C17 11 16 14 12 14 Z" /><path d="M12 14 V19" />',
  };
  const wrap = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  wrap.setAttribute("width", "22");
  wrap.setAttribute("height", "22");
  wrap.setAttribute("viewBox", "0 0 24 24");
  wrap.setAttribute("fill", "none");
  wrap.setAttribute("stroke", "currentColor");
  wrap.setAttribute("stroke-width", "1.6");
  wrap.setAttribute("stroke-linecap", "round");
  wrap.setAttribute("stroke-linejoin", "round");
  wrap.innerHTML = paths[name] || paths.plate;
  wrap.querySelectorAll("*").forEach((node) => {
    node.setAttribute("fill", "none");
    node.setAttribute("stroke", "currentColor");
    node.setAttribute("stroke-width", "1.6");
    node.setAttribute("stroke-linecap", "round");
    node.setAttribute("stroke-linejoin", "round");
  });
  return wrap;
}

function prefersReducedMotion() {
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
}

function showError(message) {
  app.replaceChildren();
  const box = el("section", "error");
  const english = (params.get("lang") || "").toLowerCase() === "en";
  box.append(el("h1", "", english ? "Page not found" : "Seite nicht gefunden"));
  box.append(el("p", "", message));
  app.append(box);
}
