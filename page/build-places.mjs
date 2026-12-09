// Writes a public page for each brand in brands/<id>.js.
// The guest card stays at index.html. Run: node build-places.mjs
// Set "origin" in site.json before publishing absolute canonical URLs.

import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

const root = path.dirname(fileURLToPath(import.meta.url));
const SCHEMA_DAYS = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
const SCHEMA_SHORT = ["Su", "Mo", "Tu", "We", "Th", "Fr", "Sa"];
const SCHEMA_TYPES = new Set([
  "CafeOrCoffeeShop",
  "Restaurant",
  "BarOrPub",
  "HairSalon",
  "FoodEstablishment",
  "LocalBusiness",
]);

const COPY = {
  de: {
    skip: "Zum Inhalt",
    menu: "Speisekarte",
    hours: "Öffnungszeiten",
    visit: "Besuch",
    faq: "Fragen",
    about: "Über uns",
    offers: "Angebote",
    cuisine: "Küche",
    table: "Tischkarte",
    directions: "Wegbeschreibung",
    where: (name) => `Wo liegt ${name}?`,
    when: (name) => `Wann hat ${name} geöffnet?`,
    reach: (name) => `Wie erreiche ich ${name}?`,
    serve: (name) => `Was bietet ${name}?`,
    facilities: (name) => `Welche Ausstattung hat ${name}?`,
  },
  en: {
    skip: "Skip to content",
    menu: "Menu",
    hours: "Opening hours",
    visit: "Visit",
    faq: "Questions",
    about: "About",
    offers: "Offers",
    cuisine: "Cuisine",
    table: "Table card",
    directions: "Directions",
    where: (name) => `Where is ${name}?`,
    when: (name) => `When is ${name} open?`,
    reach: (name) => `How do I reach ${name}?`,
    serve: (name) => `What does ${name} offer?`,
    facilities: (name) => `What facilities does ${name} have?`,
  },
};

const originArg = process.argv.indexOf("--origin");
const origin = stripSlash(
  originArg > 0 ? process.argv[originArg + 1] : JSON.parse(fs.readFileSync(path.join(root, "site.json"), "utf8")).origin || ""
);

const brands = fs
  .readdirSync(path.join(root, "brands"))
  .filter((name) => name.endsWith(".js") && name !== "template.js")
  .map((name) => loadBrand(path.join(root, "brands", name)));

const pages = [];
for (const source of brands) {
  const langs = availableLangs(source);
  for (const lang of langs) {
    const brand = localize(source, lang);
    const file = writePage(source, brand, lang, langs);
    pages.push(file);
  }
}

writeRobots();
writeSitemap(pages);
console.log(pages.map((page) => page.loc).join("\n"));

function loadBrand(file) {
  const sandbox = { window: {}, console };
  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(file, "utf8"), sandbox, { filename: file });
  const brand = sandbox.window.BRAND;
  if (!brand || !/^[a-z0-9-]+$/.test(brand.id || "")) {
    throw new Error(`Missing brand id in ${file}`);
  }
  return brand;
}

function availableLangs(brand) {
  const base = (brand.ui && brand.ui.lang) || "de";
  const extra = Object.keys(brand.locales || {}).filter((code) => code === "en");
  return [base, ...extra.filter((code) => code !== base)];
}

function localize(brand, lang) {
  const base = (brand.ui && brand.ui.lang) || "de";
  const locale = lang === base ? null : brand.locales && brand.locales[lang];
  if (!locale) return brand;
  const next = { ...brand, ui: { ...brand.ui, ...(locale.ui || {}), lang } };
  ["about", "sampleNote", "slogan", "kicker", "place", "address", "name", "wordmark", "headline", "lede"].forEach((key) => {
    if (locale[key]) next[key] = locale[key];
  });
  if (locale.profile) {
    next.profile = {
      ...(brand.profile || {}),
      ...locale.profile,
      address: { ...((brand.profile && brand.profile.address) || {}), ...(locale.profile.address || {}) },
    };
  }
  if (locale.menuGroups) {
    next.menuGroups = (brand.menuGroups || []).map((group, index) => {
      const copy = locale.menuGroups[index] || {};
      return {
        ...group,
        title: copy.title || group.title,
        note: copy.note ?? group.note,
        items: (group.items || []).map((item, itemIndex) => {
          const itemCopy = (copy.items && copy.items[itemIndex]) || {};
          return { ...item, name: itemCopy.name || item.name, detail: itemCopy.detail ?? item.detail };
        }),
      };
    });
  }
  if (locale.reviewIntro) next.reviewIntro = { ...(brand.reviewIntro || {}), ...locale.reviewIntro };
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
      return { ...item, title: copy.title || item.title, detail: copy.detail ?? item.detail };
    });
  }
  if (Number.isInteger(locale.menuLead) && next.menus && next.menus[locale.menuLead]) {
    const menus = next.menus.slice();
    const [lead] = menus.splice(locale.menuLead, 1);
    menus.unshift(lead);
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

function writePage(source, brand, lang, langs) {
  const copy = COPY[lang] || COPY.de;
  const base = (source.ui && source.ui.lang) || "de";
  const locale = lang === base ? null : source.locales && source.locales[lang];
  const profile = brand.profile || {};
  const description = clip(
    (locale && locale.profile && locale.profile.description) ||
      (!locale && profile.description) ||
      brand.lede ||
      brand.about ||
      brand.name,
    180
  );
  const publicAbout = (locale && locale.profile && locale.profile.publicAbout) || (!locale && profile.publicAbout) || brand.about;
  const name = brand.name || brand.wordmark || brand.id;
  const place = [name, brand.place].filter(Boolean).join(" – ");
  const title = place;
  const slugPath = lang === base ? `/places/${brand.id}/` : `/places/${brand.id}/${lang}/`;
  const absolute = origin ? `${origin}${slugPath}` : "";
  const indexable = profile.index === true;
  const questions = faqs(brand, copy, name);
  const colors = brand.colors || {};
  const dark = isDark(colors.paper);
  const call = action(brand, "call");
  const reserve = action(brand, "reserve");
  const review = action(brand, "review");
  const directions = directionsUrl(brand);
  const phone = (call && call.hint) || profile.telephone || "";
  const nav = [
    (brand.menuGroups || []).length || (brand.menus || []).length ? ["#menu", copy.menu] : null,
    (brand.notices || []).length ? ["#offers", copy.offers] : null,
    (brand.hours || []).length ? ["#hours", copy.hours] : null,
    brand.address ? ["#visit", copy.visit] : null,
    questions.length ? ["#faq", copy.faq] : null,
  ].filter(Boolean);

  const html = `<!DOCTYPE html>
<html lang="${esc(lang)}" class="${dark ? "is-dark" : ""}">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${esc(title)}</title>
  <meta name="description" content="${esc(description)}" />
  <meta name="robots" content="${indexable ? "index,follow" : "noindex"}" />
  <meta name="theme-color" content="${esc(safeColor(colors.paper, "#fffdfb"))}" />
  ${absolute ? `<link rel="canonical" href="${esc(absolute)}" />` : ""}
  ${hreflang(brand.id, langs, base)}
  <meta property="og:title" content="${esc(title)}" />
  <meta property="og:description" content="${esc(description)}" />
  <meta property="og:type" content="website" />
  <meta property="og:locale" content="${lang === "de" ? "de_DE" : "en_GB"}" />
  ${absolute ? `<meta property="og:url" content="${esc(absolute)}" />` : ""}
  <link rel="preconnect" href="https://fonts.googleapis.com" />
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
  <link href="https://fonts.googleapis.com/css2?family=Bodoni+Moda:opsz,wght@6..96,560;6..96,700&amp;family=Outfit:wght@400;500;600;700&amp;display=swap" rel="stylesheet" />
  <link rel="stylesheet" href="/css/place.css?v=3" />
  <script type="application/ld+json">${jsonLd(businessGraph(brand, name, description, absolute, questions))}</script>
</head>
<body style="${vars(colors)}">
  <a class="skip" href="#content">${esc(copy.skip)}</a>
  <header class="bar">
    <a class="logo" href="#top">${esc(brand.wordmark || name)}</a>
    <nav class="nav" aria-label="${esc(name)}">
      ${nav.map(([href, label]) => `<a href="${href}">${esc(label)}</a>`).join("\n      ")}
    </nav>
    ${langNav(lang, langs, base)}
  </header>
  <main class="wrap" id="content">
    <section class="hero" id="top">
      ${brand.kicker || brand.place ? `<p class="kicker">${esc(brand.kicker || brand.place)}</p>` : ""}
      <h1>${esc(name)}</h1>
      ${brand.lede ? `<p class="lede">${esc(brand.lede)}</p>` : ""}
      ${cuisineLine(profile, copy)}
      ${brand.address ? `<p class="address">${esc(brand.address)}</p>` : ""}
      <div class="actions">
        ${call && safeHref(call.href) ? button(call.href, call.label, false) : ""}
        ${reserve && safeHref(reserve.href) ? button(reserve.href, reserve.label, true) : ""}
        ${directions ? button(directions, copy.directions, true) : ""}
      </div>
      ${review && safeHref(review.href) ? `<p class="review-note">${esc((brand.reviewIntro && brand.reviewIntro.text) || "")} <a href="${esc(safeHref(review.href))}">${esc(review.label)}</a></p>` : ""}
    </section>
    ${publicAbout ? `<section class="about panel" id="about"><h2>${esc(copy.about)}</h2><p>${esc(publicAbout)}</p>${factList(brand.facts)}</section>` : factList(brand.facts)}
    ${menuSection(brand, copy)}
    ${offerSection(brand, copy)}
    ${hoursSection(brand, copy)}
    ${visitSection(brand, copy, directions, phone)}
    ${faqSection(questions, copy)}
    <p class="foot">
      ${brand.sampleNote ? `${esc(brand.sampleNote)} ` : ""}
      <a href="/?brand=${esc(brand.id)}&amp;entry=menu${lang === base ? "" : `&amp;lang=${esc(lang)}`}">${esc(copy.table)}</a>
    </p>
  </main>
</body>
</html>
`;

  const dir = path.join(root, "places", brand.id, lang === base ? "" : lang);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, "index.html"), html);
  return { loc: absolute || slugPath, indexable, path: slugPath };
}

function businessGraph(brand, name, description, absolute, questions) {
  const profile = brand.profile || {};
  const type = SCHEMA_TYPES.has(profile.schemaType) ? profile.schemaType : "FoodEstablishment";
  const node = {
    "@type": type,
    name,
    description,
  };
  if (absolute) node.url = absolute;
  if (profile.telephone && /^\+[0-9]{6,15}$/.test(profile.telephone)) node.telephone = profile.telephone;
  if (profile.priceRange && /^[€$£]{1,4}$/.test(profile.priceRange)) node.priceRange = profile.priceRange;
  if ((profile.servesCuisine || []).length) node.servesCuisine = profile.servesCuisine;
  const address = postalAddress(profile, brand);
  if (address) node.address = address;
  const hours = openingHours(brand);
  if (hours.text.length) node.openingHours = hours.text;
  if (hours.spec.length) node.openingHoursSpecification = hours.spec;
  const sameAs = (brand.links || []).map((link) => safeHref(link.href)).filter((href) => href.startsWith("http"));
  if (sameAs.length) node.sameAs = [...new Set(sameAs)];
  const menu = menuNode(brand);
  if (menu) node.hasMenu = menu;
  const graph = [node];
  if (questions.length) {
    graph.push({
      "@type": "FAQPage",
      mainEntity: questions.map((item) => ({
        "@type": "Question",
        name: item.q,
        acceptedAnswer: { "@type": "Answer", text: item.a },
      })),
    });
  }
  return { "@context": "https://schema.org", "@graph": graph };
}

function postalAddress(profile, brand) {
  const address = (profile && profile.address) || {};
  const street = address.streetAddress || brand.address;
  if (!street) return null;
  const node = { "@type": "PostalAddress", streetAddress: street };
  if (address.addressLocality) node.addressLocality = address.addressLocality;
  if (address.postalCode) node.postalCode = address.postalCode;
  if (address.addressCountry) node.addressCountry = address.addressCountry;
  return node;
}

function openingHours(brand) {
  const text = [];
  const spec = [];
  for (const row of brand.hours || []) {
    const open = clock(row.open);
    const close = clock(row.close);
    for (const day of row.days || []) {
      if (!SCHEMA_SHORT[day]) continue;
      text.push(`${SCHEMA_SHORT[day]} ${open}-${close}`);
      spec.push({
        "@type": "OpeningHoursSpecification",
        dayOfWeek: SCHEMA_DAYS[day],
        opens: open === "24:00" ? "00:00" : open,
        closes: close === "24:00" ? "23:59" : close,
      });
    }
  }
  return { text, spec };
}

function menuNode(brand) {
  const groups = brand.menuGroups || [];
  if (groups.length) {
    return {
      "@type": "Menu",
      hasMenuSection: groups.map((group) => ({
        "@type": "MenuSection",
        name: group.title,
        hasMenuItem: (group.items || []).map((item) => {
          const node = { "@type": "MenuItem", name: item.name };
          if (item.detail) node.description = item.detail;
          const price = euro(item.price);
          if (price) node.offers = { "@type": "Offer", price, priceCurrency: "EUR" };
          return node;
        }),
      })),
    };
  }
  const pdf = (brand.menus || []).map((item) => safeHref(item.href)).find((href) => href.startsWith("http"));
  return pdf || null;
}

function faqs(brand, copy, name) {
  const custom = (brand.profile && brand.profile.faqs) || [];
  if (custom.length) return custom.filter((item) => item && item.q && item.a);
  const list = [];
  if (brand.address) list.push({ q: copy.where(name), a: brand.address });
  if ((brand.hours || []).length) {
    list.push({
      q: copy.when(name),
      a: brand.hours.map((row) => `${row.label}: ${clock(row.open)}–${clock(row.close)}`).join(". "),
    });
  }
  const call = action(brand, "call");
  if (call && (call.hint || (brand.profile && brand.profile.telephone))) {
    list.push({ q: copy.reach(name), a: call.hint || brand.profile.telephone });
  }
  const dishes = (brand.menuGroups || []).flatMap((group) => (group.items || []).map((item) => item.name)).filter(Boolean);
  const menus = (brand.menus || []).map((item) => item.title).filter(Boolean);
  const offer = dishes.length ? dishes.join(", ") : menus.join(", ");
  if (offer) list.push({ q: copy.serve(name), a: offer });
  if ((brand.facts || []).length) list.push({ q: copy.facilities(name), a: brand.facts.join(", ") });
  return list;
}

function menuSection(brand, copy) {
  const groups = brand.menuGroups || [];
  const menus = brand.menus || [];
  if (!groups.length && !menus.length) return "";
  const blocks = groups
    .map(
      (group) => `<section class="group">
        <h3>${esc(group.title || "")}</h3>
        ${group.note ? `<p class="note">${esc(group.note)}</p>` : ""}
        <div class="dishes">
          ${(group.items || [])
            .map(
              (item) => `<div class="dish"><div><strong>${esc(item.name || "")}</strong>${
                item.detail ? `<small>${esc(item.detail)}</small>` : ""
              }</div>${item.price ? `<b>${esc(item.price)}</b>` : ""}</div>`
            )
            .join("")}
        </div>
      </section>`
    )
    .join("");
  const cards = menus
    .map((item) => {
      const href = safeHref(item.href);
      const inner = `<strong>${esc(item.title || "")}</strong>${item.detail ? `<span>${esc(item.detail)}</span>` : ""}`;
      const external = href.startsWith("http") ? ' target="_blank" rel="noopener noreferrer"' : "";
      return href
        ? `<a class="card" href="${esc(href)}"${external}>${inner}</a>`
        : `<div class="card">${inner}</div>`;
    })
    .join("");
  return `<section class="panel" id="menu"><h2>${esc(copy.menu)}</h2>${blocks}${
    cards ? `<div class="cards">${cards}</div>` : ""
  }</section>`;
}

function offerSection(brand, copy) {
  const notices = brand.notices || [];
  if (!notices.length) return "";
  const cards = notices
    .map(
      (notice) => `<article class="offer">
        <h3>${esc(notice.title || "")}</h3>
        ${notice.when ? `<p class="when">${esc(notice.when)}</p>` : ""}
        ${notice.price ? `<p class="price">${esc(notice.price)}</p>` : ""}
        ${notice.note ? `<p>${esc(notice.note)}</p>` : ""}
      </article>`
    )
    .join("");
  return `<section class="panel" id="offers"><h2>${esc(copy.offers)}</h2><div class="offers">${cards}</div></section>`;
}

function hoursSection(brand, copy) {
  if (!(brand.hours || []).length) return "";
  const rows = brand.hours
    .map(
      (row) =>
        `<tr><th scope="row">${esc(row.label || "")}</th><td>${esc(clock(row.open))}–${esc(clock(row.close))}</td></tr>`
    )
    .join("");
  return `<section class="panel" id="hours"><h2>${esc(copy.hours)}</h2><table class="hours">${rows}</table></section>`;
}

function visitSection(brand, copy, directions, phone) {
  if (!brand.address && !phone) return "";
  const links = (brand.links || [])
    .filter((link) => safeHref(link.href))
    .map(
      (link) =>
        `<a href="${esc(safeHref(link.href))}"${safeHref(link.href).startsWith("http") ? ' target="_blank" rel="noopener noreferrer"' : ""}>${esc(
          link.label || link.href
        )}</a>`
    )
    .join("");
  return `<section class="visit panel" id="visit"><h2>${esc(copy.visit)}</h2>
    ${brand.address ? `<p>${directions ? `<a href="${esc(directions)}">${esc(brand.address)}</a>` : esc(brand.address)}</p>` : ""}
    ${phone ? `<p>${esc(phone)}</p>` : ""}
    ${links ? `<div class="links">${links}</div>` : ""}
  </section>`;
}

function faqSection(questions, copy) {
  if (!questions.length) return "";
  const blocks = questions.map((item) => `<h3>${esc(item.q)}</h3><p>${esc(item.a)}</p>`).join("");
  return `<section class="faq panel" id="faq"><h2>${esc(copy.faq)}</h2>${blocks}</section>`;
}

function factList(facts) {
  if (!(facts || []).length) return "";
  return `<ul class="facts">${facts.map((fact) => `<li>${esc(fact)}</li>`).join("")}</ul>`;
}

function cuisineLine(profile, copy) {
  const cuisine = profile.servesCuisine || [];
  if (!cuisine.length) return "";
  const price = profile.priceRange && /^[€$£]{1,4}$/.test(profile.priceRange) ? ` · ${profile.priceRange}` : "";
  return `<p class="meta-line">${esc(copy.cuisine)}: ${esc(cuisine.join(", "))}${esc(price)}</p>`;
}

function langNav(lang, langs, base) {
  if (langs.length < 2) return "";
  const links = langs
    .map((code) => {
      const current = code === lang ? ' aria-current="true"' : "";
      const target = code === lang ? "./" : code === base ? "../" : `${code}/`;
      return `<a href="${target}" hreflang="${code}" lang="${code}"${current}>${esc(code.toUpperCase())}</a>`;
    })
    .join("");
  return `<nav class="langs" aria-label="Language">${links}</nav>`;
}

function hreflang(id, langs, base) {
  if (langs.length < 2) return "";
  return langs
    .map((code) => {
      const href = absolutePath(id, code, base);
      return `<link rel="alternate" hreflang="${code}" href="${esc(href)}" />`;
    })
    .concat([`<link rel="alternate" hreflang="x-default" href="${esc(absolutePath(id, base, base))}" />`])
    .join("\n  ");
}

function absolutePath(id, lang, base) {
  const slugPath = lang === base ? `/places/${id}/` : `/places/${id}/${lang}/`;
  return origin ? `${origin}${slugPath}` : slugPath;
}

function button(href, label, ghost) {
  const safe = safeHref(href);
  if (!safe) return "";
  const external = safe.startsWith("http") ? ' target="_blank" rel="noopener noreferrer"' : "";
  return `<a class="btn${ghost ? " ghost" : ""}" href="${esc(safe)}"${external}>${esc(label || "")}</a>`;
}

function action(brand, id) {
  return (brand.actions || []).find((item) => item.id === id);
}

function directionsUrl(brand) {
  const given = safeHref(brand.directionsUrl);
  if (given) return given;
  if (!brand.address) return "";
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(brand.address)}`;
}

function writeRobots() {
  const sitemap = origin ? `\nSitemap: ${origin}/sitemap.xml\n` : "\n";
  const body = `User-agent: OAI-SearchBot
Allow: /places/

User-agent: *
Allow: /places/
Disallow: /brands/
Disallow: /js/
${sitemap}`;
  fs.writeFileSync(path.join(root, "robots.txt"), body);
}

function writeSitemap(pages) {
  const urls = pages
    .filter((page) => page.indexable && origin)
    .map((page) => `  <url><loc>${esc(page.loc)}</loc></url>`)
    .join("\n");
  const xml = `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
${urls}
</urlset>
`;
  fs.writeFileSync(path.join(root, "sitemap.xml"), xml);
}

function vars(colors) {
  const pairs = [
    ["--bg", safeColor(colors.bg, "#efe6dc")],
    ["--paper", safeColor(colors.paper, "#fffdfb")],
    ["--ink", safeColor(colors.ink, "#1b1412")],
    ["--muted", safeColor(colors.muted, "#6f625c")],
    ["--line", safeColor(colors.line, "#eadfd4")],
    ["--accent", safeColor(colors.accent, "#ef1c25")],
    ["--accent-strong", safeColor(colors.accentStrong, colors.accent || "#c81018")],
  ];
  return pairs.map(([key, value]) => `${key}:${value}`).join(";");
}

function clock(value) {
  const [rawHour, rawMinute] = String(value || "0:00").split(":");
  const hour = Number(rawHour);
  const minute = Number(rawMinute);
  if (!Number.isFinite(hour) || !Number.isFinite(minute)) return "00:00";
  if (hour === 24) return "24:00";
  const wrapped = ((hour % 24) + 24) % 24;
  return `${String(wrapped).padStart(2, "0")}:${String(minute).padStart(2, "0")}`;
}

function euro(value) {
  const match = String(value || "").replace(/\s/g, "").match(/(\d+)(?:[.,](\d{1,2}))?/);
  if (!match) return "";
  return `${Number(match[1])}.${(match[2] || "00").padEnd(2, "0").slice(0, 2)}`;
}

function jsonLd(value) {
  return JSON.stringify(value).replace(/</g, "\\u003c");
}

function clip(value, max) {
  const text = String(value || "").replace(/\s+/g, " ").trim();
  if (text.length <= max) return text;
  return `${text.slice(0, max - 1).trim()}…`;
}

function safeHref(href) {
  const value = String(href || "").trim();
  if (/^(https?:\/\/|tel:|mailto:)/i.test(value)) return value;
  return "";
}

function safeColor(value, fallback) {
  const color = String(value || "").trim();
  if (/^#[0-9a-fA-F]{3,8}$/.test(color)) return color;
  if (/^rgba?\([0-9.,\s%]+\)$/.test(color)) return color;
  return fallback;
}

function isDark(color) {
  const hex = String(color || "").trim();
  if (!/^#[0-9a-fA-F]{6}$/.test(hex)) return false;
  const r = parseInt(hex.slice(1, 3), 16);
  const g = parseInt(hex.slice(3, 5), 16);
  const b = parseInt(hex.slice(5, 7), 16);
  return (r * 299 + g * 587 + b * 114) / 1000 < 140;
}

function esc(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function stripSlash(value) {
  return String(value || "").trim().replace(/\/+$/, "");
}
