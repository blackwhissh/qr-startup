// Writes a public page for each brand in brands/<id>.js.
// The guest card stays at index.html. Run: node build-places.mjs
// Set "origin" in site.json before publishing absolute canonical URLs.
//
// Staging / recoverable publish (QR-17):
//   --page-root <dir>     site.json / template assets root (default: this folder)
//   --brands-dir <dir>    brand JS inputs (default: <page-root>/brands)
//   --places-dir <dir>    generated HTML output (default: <page-root>/places)
//   --only <slug>         build a single brand
//   --skip-site           do not write robots.txt / sitemap.xml
//   --skip-places         only refresh robots/sitemap from existing brands

import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";
import { formatMarketAddress, resolveMarket } from "./market.mjs";

const defaultRoot = path.dirname(fileURLToPath(import.meta.url));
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
    privacy: "Datenschutz",
    contact: "Kontakt",
    directions: "Wegbeschreibung",
    where: (name) => `Wo liegt ${name}?`,
    when: (name) => `Wann hat ${name} geöffnet?`,
    reach: (name) => `Wie erreiche ich ${name}?`,
    serve: (name) => `Was bietet ${name}?`,
    facilities: (name) => `Welche Ausstattung hat ${name}?`,
  },
  ka: {
    skip: "შინაარსზე გადასვლა",
    menu: "მენიუ",
    hours: "სამუშაო საათები",
    visit: "ვიზიტი",
    faq: "კითხვები",
    about: "ჩვენ შესახებ",
    offers: "შეთავაზებები",
    cuisine: "სამზარეულო",
    table: "მაგიდის ბარათი",
    privacy: "კონფიდენციალურობა",
    contact: "კონტაქტი",
    directions: "მიმართულება",
    where: (name) => `სად მდებარეობს ${name}?`,
    when: (name) => `როდის არის ღია ${name}?`,
    reach: (name) => `როგორ დავუკავშირდე ${name}-ს?`,
    serve: (name) => `რას გთავაზობთ ${name}?`,
    facilities: (name) => `რა აქვს ${name}-ს?`,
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

function argValue(flag) {
  const index = process.argv.indexOf(flag);
  return index > 0 ? process.argv[index + 1] : "";
}

const root = path.resolve(argValue("--page-root") || defaultRoot);
const brandsDir = path.resolve(argValue("--brands-dir") || path.join(root, "brands"));
const placesDir = path.resolve(argValue("--places-dir") || path.join(root, "places"));
const onlySlug = argValue("--only");
const skipSite = process.argv.includes("--skip-site");
const skipPlaces = process.argv.includes("--skip-places");

const originArg = process.argv.indexOf("--origin");
const origin = stripSlash(
  originArg > 0
    ? process.argv[originArg + 1]
    : JSON.parse(fs.readFileSync(path.join(root, "site.json"), "utf8")).origin || ""
);

const brandFiles = fs
  .readdirSync(brandsDir)
  .filter((name) => name.endsWith(".js") && name !== "template.js")
  .filter((name) => !onlySlug || name === `${onlySlug}.js`)
  .map((name) => path.join(brandsDir, name));

if (onlySlug && brandFiles.length === 0) {
  throw new Error(`No brand file for slug ${onlySlug} in ${brandsDir}`);
}

const brands = brandFiles.map((file) => loadBrand(file));

const pages = [];
if (!skipPlaces) {
  for (const source of brands) {
    const langs = availableLangs(source);
    for (const lang of langs) {
      const brand = applyApprovedTranslations(localize(source, lang), lang);
      const file = writePage(source, brand, lang, langs);
      pages.push(file);
    }
  }
}

if (!skipSite) {
  // Site files always reflect the full brands directory next to page root (not a partial stage).
  const siteBrands = fs
    .readdirSync(path.join(root, "brands"))
    .filter((name) => name.endsWith(".js") && name !== "template.js")
    .map((name) => loadBrand(path.join(root, "brands", name)));
  const sitePages = [];
  for (const source of siteBrands) {
    for (const lang of availableLangs(source)) {
      const base = (source.ui && source.ui.lang) || "de";
      const slugPath = lang === base ? `/places/${source.id}/` : `/places/${source.id}/${lang}/`;
      const absolute = origin ? `${origin}${slugPath}` : "";
      sitePages.push({
        loc: absolute || slugPath,
        indexable: source.profile && source.profile.index === true,
        path: slugPath,
      });
    }
  }
  writeRobots();
  writeSitemap(sitePages);
}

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
  return {
    ...item,
    name: translation.name || item.name,
    detail: translation.detail ?? item.detail,
  };
}

function passportLine(item, lang) {
  const passport = item.passport;
  if (!passport) return "";
  const en = lang === "en";
  const labels = { gluten: en ? "Gluten" : "Gluten", milk: en ? "Milk" : "Milch", nuts: en ? "Nuts" : "Nüsse", vegan: "Vegan" };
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
          return approvedPassport({ ...item, name: itemCopy.name || item.name, detail: itemCopy.detail ?? item.detail }, lang);
        }),
      };
    });
  }
  if (locale.reviewIntro) next.reviewIntro = { ...(brand.reviewIntro || {}), ...locale.reviewIntro };
  if (locale.facts) next.facts = locale.facts.slice();
  next.highlights = (brand.highlights || []).map((photo, i) => ({ ...photo, ...locale.highlights?.[i] }));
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

function placeType(brand) {
  switch (brand.profile?.schemaType) {
    case "CafeOrCoffeeShop": return "cafe";
    case "Restaurant": case "FoodEstablishment": return "restaurant";
    case "BarOrPub": return "bar";
    case "HairSalon": return "barbershop";
    default: return "other";
  }
}

function photoPath(src) {
  if (typeof src !== "string") return "";
  if (/^https:\/\//i.test(src)) return src;
  if (/^\/?img\/[\w./-]+$/i.test(src) && !src.includes("..")) return "/" + src.replace(/^\//, "");
  return /^\/media\/[a-z0-9-]+\/[a-f0-9]{16}$/.test(src) ? src : "";
}

function writePage(source, incoming, lang, langs) {
  const market = resolveMarket(incoming);
  const brand = { ...incoming, address: formatMarketAddress(incoming, market) || incoming.address };
  const type = placeType(brand);
  const en = lang === "en";
  const services = type === "barbershop" || type === "other";
  const copy = { ...(COPY[lang] || (market.fallback ? COPY.en : COPY.de)), all: en ? "All" : lang === "ka" ? "ყველა" : "Alle" };
  if (services) {
    copy.menu = en ? "Services" : lang === "ka" ? "მომსახურება" : "Leistungen";
    copy.table = en ? "Digital card" : lang === "ka" ? "ციფრული ბარათი" : "Digitale Karte";
    copy.serve = name => en ? `What services does ${name} offer?` : lang === "ka" ? `${name} რა მომსახურებას გთავაზობთ?` : `Welche Leistungen bietet ${name} an?`;
  }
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
  const colors = profile.pageColors || brand.colors || {};
  const dark = isDark(colors.paper);
  const call = action(brand, "call");
  const reserve = action(brand, "reserve");
  const review = action(brand, "review");
  const directions = directionsUrl(brand);
  const phone = (call && call.hint) || profile.telephone || "";
  const menu = menuSection(brand, copy, lang !== base);
  const photos = [
    { ...brand.hero, alt: locale?.heroAlt || brand.hero?.alt },
    ...(brand.highlights || []).map((photo, i) => ({ ...photo, alt: locale?.highlights?.[i]?.alt || photo.alt })),
  ].filter(photo => photoPath(photo.src));
  const booking = reserve && safeHref(reserve.href) ? reserve : call;
  const book = booking ? button(booking.href, booking.label, false) : "";
  const menuLink = menu ? `<a class="btn" href="#menu">${esc(services ? copy.menu : en ? "Explore menu" : lang === "ka" ? "მენიუს ნახვა" : "Zur Speisekarte")} <span aria-hidden="true">↓</span></a>` : "";
  const nav = [
    publicAbout ? ["#about", copy.about] : null,
    (brand.menuGroups || []).length || (brand.menus || []).length ? ["#menu", copy.menu] : null,
    (brand.notices || []).length ? ["#offers", copy.offers] : null,
    (brand.hours || []).length ? ["#hours", copy.hours] : null,
    brand.address ? ["#visit", copy.visit] : null,
    questions.length ? ["#faq", copy.faq] : null,
  ].filter(Boolean);

  const html = `<!DOCTYPE html>
<html lang="${esc(lang)}" class="${dark ? "is-dark" : ""}" data-currency="${esc(market.currency)}" data-timezone="${esc(market.timezone)}" data-market="${esc(market.code)}">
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
  <meta property="og:locale" content="${lang === "de" ? "de_DE" : lang === "ka" ? "ka_GE" : "en_GB"}" />
  ${absolute ? `<meta property="og:url" content="${esc(absolute)}" />` : ""}
  <link rel="stylesheet" href="/css/place.css?v=6" />
  <script src="/js/menu-schedule.js?v=1"></script>
  <script defer src="/js/place.js?v=2"></script>
  <script type="application/ld+json">${jsonLd(businessGraph(brand, name, description, absolute, questions))}</script>
</head>
<body data-type="${type}" style="${vars(colors)}">
  <a class="skip" href="#content">${esc(copy.skip)}</a>
  <main id="content">
  <section class="hero${photos.length ? " pictured" : ""}" id="top">
    ${photos.map((photo, i) => `<img class="slide" src="${esc(photoPath(photo.src))}" alt="${esc(photo.alt || "")}" ${i ? 'aria-hidden="true" loading="lazy"' : 'fetchpriority="high"'}>`).join("")}
    <header class="bar">
    <a class="logo" href="#top">${esc(brand.wordmark || name)}</a>
    <nav class="nav" aria-label="${esc(name)}">
      ${nav.map(([href, label]) => `<a href="${href}">${esc(label)}</a>`).join("\n      ")}
    </nav>
    ${langNav(lang, langs, base)}${directions ? button(directions, copy.directions, true) : ""}
    <button class="toggle" hidden aria-expanded="false" aria-label="Navigation">☰</button>
  </header>
    <div class="intro">
      <p class="kicker">${esc([brand.kicker || ({cafe:"Café",restaurant:"Restaurant",bar:"Bar",barbershop:"Barbershop"})[type], brand.place].filter(Boolean).join(" · "))}</p>
      <h1>${esc(name)}</h1>
      ${brand.lede ? `<p class="lede">${esc(brand.lede)}</p>` : ""}
      <div class="actions">${services || type === "restaurant" ? book + menuLink : menuLink + book}</div>
    </div>
    <div class="base">
      <span>${directions ? `<a href="${esc(directions)}"><svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg> ${esc(brand.address || copy.directions)}</a>` : esc(brand.address || "")}</span>
      ${photos.length > 1 ? `<div class="gallery" hidden>
        <button aria-label="${en ? "Previous photo" : lang === "ka" ? "წინა ფოტო" : "Vorheriges Foto"}">←</button>
        <output>01 / ${String(photos.length).padStart(2,"0")}</output>
        <button aria-label="${en ? "Next photo" : lang === "ka" ? "შემდეგი ფოტო" : "Nächstes Foto"}">→</button>
      </div>` : ""}
    </div>
    </section>
    <div class="wrap">
    ${menu}
    ${publicAbout ? `<section class="about panel" id="about"><h2>${esc(copy.about)}</h2><div><p>${esc(publicAbout)}</p>${cuisineLine(profile, copy)}${factList(brand.facts)}</div></section>` : cuisineLine(profile, copy) + factList(brand.facts)}
    ${offerSection(brand, copy)}
    <div class="location">${hoursSection(brand, copy)}${visitSection(brand, copy, directions, phone)}</div>
    <div class="contact">
      ${call ? button(call.href, call.label, false) : ""}
      ${directions ? button(directions, copy.directions, true) : ""}
      ${review && safeHref(review.href) ? `<p class="review-note">${esc(brand.reviewIntro?.text || "")} <a href="${esc(safeHref(review.href))}">${esc(review.label)}</a></p>` : ""}
    </div>
    ${faqSection(questions, copy)}
    <p class="foot">
      ${brand.sampleNote ? `${esc(brand.sampleNote)} ` : ""}
      <a href="/?brand=${esc(brand.id)}&amp;entry=menu${lang === base ? "" : `&amp;lang=${esc(lang)}`}">${esc(copy.table)}</a>
      · <a href="${lang === "en" ? "/privacy?lang=en" : "/privacy"}">${lang === "en" ? "Privacy" : lang === "ka" ? copy.privacy : "Datenschutz"}</a>
      · <a href="/contact">${lang === "en" ? "Contact" : lang === "ka" ? copy.contact : "Kontakt"}</a>
    </p>
    </div>
  </main>
  ${source.menuSchedule ? `<script type="application/json" id="menu-schedule">${jsonLd({
    timezone: source.timezone || resolveMarket(source).timezone,
    allowTimePreview: Boolean(source.allowTimePreview),
    menuGroups: source.menuGroups || [],
    menuSchedule: source.menuSchedule,
  })}</script>` : ""}
</body>
</html>
`;

  const dir = path.join(placesDir, brand.id, lang === base ? "" : lang);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, "index.html"), html);
  return { loc: absolute || slugPath, indexable, path: slugPath };
}

function businessGraph(brand, name, description, absolute, questions) {
  const profile = brand.profile || {};
  const type = SCHEMA_TYPES.has(profile.schemaType) ? profile.schemaType : "LocalBusiness";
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
  if (menu && ["cafe", "restaurant", "bar"].includes(placeType(brand))) node.hasMenu = menu;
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
  const market = resolveMarket(brand);
  const node = { "@type": "PostalAddress", streetAddress: formatMarketAddress(brand, market) || street };
  if (address.addressLocality) node.addressLocality = address.addressLocality;
  if (address.postalCode && market.addressFormat !== "ge") node.postalCode = address.postalCode;
  if (address.addressCountry) node.addressCountry = address.addressCountry;
  else if (!market.fallback) node.addressCountry = market.code;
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
          const currency = resolveMarket(brand).currency;
          if (price && currency) node.offers = { "@type": "Offer", price, priceCurrency: currency };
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

function menuSection(brand, copy, en) {
  const groups = brand.menuGroups || [];
  const menus = brand.menus || [];
  if (!groups.length && !menus.length) return "";
  const blocks = groups
    .map(
      (group) => `<section class="group"${group.id ? ` data-group-id="${esc(group.id)}"` : ""}>
        <h3>${esc(group.title || "")}</h3>
        ${group.note ? `<p class="note">${esc(group.note)}</p>` : ""}
        <div class="dishes">
          ${(group.items || [])
            .map(
              (item) => {
                const image = photoPath(item.src || brand.highlights?.find(photo => photo.group === group.id && photo.title === item.name)?.src);
                const sold = item.available === false;
                return `<div class="dish${sold ? " sold-out" : ""}"${item.id ? ` data-item-id="${esc(item.id)}"` : ""}>${image ? `<img loading="lazy" src="${esc(image)}" alt="">` : ""}<div><strong>${esc(item.name || "")}</strong>${
                item.detail ? `<small>${esc(item.detail)}</small>` : ""
              }${sold ? `<small class="sold-out-label">${en ? "Sold out" : "Ausverkauft"}</small>` : ""}${passportLine(item, en ? "en" : "de") ? `<small class="passport">${esc(passportLine(item, en ? "en" : "de"))}</small>` : ""}</div>${item.price ? `<b>${esc(item.price)}</b>` : ""}</div>`;
              }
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
  const filters = groups.length > 1 ? `<div class="filters" hidden><button aria-pressed="true">${copy.all}</button>${groups.map(group => `<button aria-pressed="false">${esc(group.title)}</button>`).join("")}</div>` : "";
  return `<section class="panel" id="menu"><div class="menu-head"><h2>${esc(copy.menu)}</h2>${filters}</div><div class="groups">${blocks}</div>${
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
  const blocks = questions.map((item) => `<details><summary>${esc(item.q)}</summary><p>${esc(item.a)}</p></details>`).join("");
  return `<section class="faq panel" id="faq"><h2>${esc(copy.faq)}</h2>${blocks}</section>`;
}

function factList(facts) {
  if (!(facts || []).length) return "";
  return `<ul class="facts">${facts.map((fact) => `<li>${esc(fact)}</li>`).join("")}</ul>`;
}

function cuisineLine(profile, copy) {
  const cuisine = profile.servesCuisine || [];
  if (!cuisine.length) return "";
  const price = profile.priceRange && /^[€₾$£]{1,4}$/.test(profile.priceRange) ? ` · ${profile.priceRange}` : "";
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
