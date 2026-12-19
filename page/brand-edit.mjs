// Reads and updates the editable part of a brand file.
// Usage: node brand-edit.mjs read <slug>
//        node brand-edit.mjs read-document <slug>
//        node brand-edit.mjs apply <slug>   (JSON on stdin)
// Brands are resolved under BRAND_EDIT_ROOT/brands (or ./brands next to this file).
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

const root = process.env.BRAND_EDIT_ROOT
  ? path.resolve(process.env.BRAND_EDIT_ROOT)
  : path.dirname(fileURLToPath(import.meta.url));

const command = process.argv[2] || "";
const slug = process.argv[3] || "";
const commands = new Set(["read", "read-document", "apply"]);

if (!/^[a-z0-9-]{2,40}$/.test(slug) || !commands.has(command)) {
  fail("Unknown business.");
}

const brands = path.resolve(root, "brands");
const file = path.resolve(brands, `${slug}.js`);
if (path.dirname(file) !== brands) fail("Unknown business.");

try {
  if (command === "read") {
    process.stdout.write(JSON.stringify(view(load())));
  } else if (command === "read-document") {
    process.stdout.write(JSON.stringify(load()));
  } else {
    const patch = JSON.parse(fs.readFileSync(0, "utf8"));
    const brand = load();
    // Revision is concurrency metadata for the content API; strip before brand mutation.
    if (patch && typeof patch === "object") delete patch.revision;
    update(brand, patch);
    const text =
      "window.BRAND = " +
      JSON.stringify(brand, null, 2)
        .replace(/</g, "\\u003c")
        .replace(/>/g, "\\u003e")
        .replace(/\u2028/g, "\\u2028")
        .replace(/\u2029/g, "\\u2029") +
      ";\n";
    const temporary = `${file}.tmp`;
    fs.writeFileSync(temporary, text, "utf8");
    fs.copyFileSync(temporary, file);
    fs.rmSync(temporary, { force: true });
  }
} catch (error) {
  if (error && error.code === "ENOENT") {
    console.error("This business has no page to edit yet.");
  } else if (error instanceof SyntaxError) {
    console.error("The details could not be saved.");
  } else {
    console.error(error && error.stack ? error.stack : error);
    console.error("The page file could not be updated.");
  }
  process.exit(1);
}

function load() {
  const code = fs.readFileSync(file, "utf8");
  if (code.length > 1_000_000) fail("The page file is too large.");
  const sandbox = { window: {} };
  vm.createContext(sandbox);
  try {
    vm.runInContext(code, sandbox, { timeout: 1000, filename: `${slug}.js` });
  } catch (error) {
    fail("The page file could not be read.");
  }
  const brand = sandbox.window.BRAND;
  if (!brand || typeof brand !== "object" || brand.id !== slug) {
    fail("The page file does not belong to this business.");
  }
  return brand;
}

function view(brand) {
  const profile = brand.profile && typeof brand.profile === "object" ? brand.profile : {};
  const address = profile.address && typeof profile.address === "object" ? profile.address : {};
  const call = (Array.isArray(brand.actions) ? brand.actions : []).find(
    (action) => action && (action.id === "call" || action.id === "reserve") && String(action.href || "").startsWith("tel:")
  );
  return {
    name: text(brand.name),
    description: text(profile.description),
    about: text(profile.publicAbout || brand.about),
    street: text(address.streetAddress || brand.address),
    postalCode: text(address.postalCode),
    city: text(address.addressLocality),
    place: text(brand.place),
    phone: text(profile.telephone || (call && call.hint) || ""),
    hours: (Array.isArray(brand.hours) ? brand.hours : []).map((row) => ({
      label: text(row && row.label),
      days: Array.isArray(row && row.days) ? row.days.filter((day) => Number.isInteger(day) && day >= 0 && day <= 6) : [],
      open: text(row && row.open),
      close: text(row && row.close),
    })),
    menus: (Array.isArray(brand.menus) ? brand.menus : []).map((item) => ({
      title: text(item && item.title),
      detail: text(item && item.detail),
      href: text(item && item.href),
    })),
    groups: (Array.isArray(brand.menuGroups) ? brand.menuGroups : []).map((group) => ({
      id: text(group && group.id),
      title: text(group && group.title),
      note: text(group && group.note),
      items: (Array.isArray(group && group.items) ? group.items : []).map((item) => ({
        id: text(item && item.id),
        name: text(item && item.name),
        detail: text(item && item.detail),
        price: text(item && item.price),
      })),
    })),
    facts: (Array.isArray(brand.facts) ? brand.facts : []).filter((fact) => typeof fact === "string"),
    links: (Array.isArray(brand.links) ? brand.links : []).map((link) => ({
      label: text(link && link.label),
      href: text(link && link.href),
    })),
  };
}

function update(brand, patch) {
  const problem = invalid(patch, brand);
  if (problem) fail(problem);
  const profile = brand.profile && typeof brand.profile === "object" ? brand.profile : {};
  brand.profile = profile;
  const oldName = text(brand.name);
  const oldAbout = text(brand.about);
  const oldPublic = text(profile.publicAbout);
  const oldDescription = text(profile.description);
  const oldLede = text(brand.lede);

  brand.name = patch.name;
  brand.wordmark = patch.name;
  if (brand.headline === oldName) brand.headline = patch.name;
  brand.about = patch.about;
  profile.publicAbout = patch.about;
  profile.description = patch.description;
  if (oldLede && (oldLede === oldPublic || oldLede === oldAbout || oldLede === oldDescription)) {
    brand.lede = oldLede === oldDescription && oldLede !== oldAbout && oldLede !== oldPublic ? patch.description : patch.about;
  }

  const address = profile.address && typeof profile.address === "object" ? profile.address : {};
  address.streetAddress = patch.street;
  if (patch.postalCode) address.postalCode = patch.postalCode;
  else delete address.postalCode;
  address.addressLocality = patch.city;
  if (!address.addressCountry) address.addressCountry = "DE";
  profile.address = address;
  const locality = [patch.postalCode, patch.city].filter(Boolean).join(" ");
  const line = [patch.street, locality].filter(Boolean).join(", ");
  if (brand.address !== line) {
    brand.directionsUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(line)}`;
  }
  brand.address = line;
  brand.place = patch.place || patch.city;

  const tel = patch.phone.replace(/[^0-9+]/g, "");
  profile.telephone = tel.startsWith("+") ? tel : "";
  const actions = Array.isArray(brand.actions) ? brand.actions : [];
  let foundCall = false;
  for (const action of actions) {
    if (!action || typeof action !== "object") continue;
    if ((action.id === "call" || action.id === "reserve") && typeof action.href === "string" && action.href.startsWith("tel:")) {
      action.href = `tel:${tel}`;
      action.hint = patch.phone;
      foundCall = true;
    }
  }
  if (!foundCall) actions.push({ id: "call", label: "Anrufen", hint: patch.phone, href: `tel:${tel}` });
  brand.actions = actions;

  const oldHours = Array.isArray(brand.hours) ? brand.hours : [];
  brand.hours = patch.hours.map((row, index) => ({
    ...(objectAt(oldHours, index)),
    label: row.label,
    days: row.days,
    open: row.open,
    close: row.close,
  }));

  const oldMenus = Array.isArray(brand.menus) ? brand.menus : [];
  brand.menus = patch.menus.map((item, index) => ({
    ...(objectAt(oldMenus, index)),
    title: item.title,
    detail: item.detail,
    href: item.href,
  }));
  if (brand.menus.length && brand.menus[0].pin == null) brand.menus[0].pin = true;

  const oldGroups = Array.isArray(brand.menuGroups) ? brand.menuGroups : [];
  const usedIds = new Set();
  const usedItemIds = new Set();
  brand.menuGroups = patch.groups.map((group, index) => {
    const previous = findById(oldGroups, group.id) || (!group.id ? objectAt(oldGroups, index) : {});
    const previousItems = Array.isArray(previous.items) ? previous.items : [];
    let id = typeof group.id === "string" ? group.id : "";
    if (!/^[a-z0-9-]{1,40}$/.test(id) || usedIds.has(id)) {
      id = typeof previous.id === "string" && previous.id ? previous.id : "";
    }
    if (!/^[a-z0-9-]{1,40}$/.test(id) || usedIds.has(id)) id = groupId(group.title, usedIds);
    else usedIds.add(id);
    return {
      ...previous,
      id,
      icon: typeof previous.icon === "string" && previous.icon ? previous.icon : "plate",
      title: group.title,
      note: group.note,
      items: group.items.map((item, itemIndex) => {
        const prior = findById(previousItems, item.id) || (!item.id ? objectAt(previousItems, itemIndex) : {});
        let itemId = typeof item.id === "string" ? item.id : "";
        if (!/^[a-z0-9-]{1,40}$/.test(itemId) || usedItemIds.has(itemId)) {
          itemId = typeof prior.id === "string" && prior.id ? prior.id : "";
        }
        if (!/^[a-z0-9-]{1,40}$/.test(itemId) || usedItemIds.has(itemId)) itemId = groupId(item.name, usedItemIds);
        else usedItemIds.add(itemId);
        return {
          ...prior,
          id: itemId,
          name: item.name,
          detail: item.detail,
          price: item.price,
        };
      }),
    };
  });

  brand.facts = patch.facts.slice();
  const oldLinks = Array.isArray(brand.links) ? brand.links : [];
  brand.links = patch.links.map((link, index) => ({
    ...(objectAt(oldLinks, index)),
    label: link.label,
    href: link.href,
  }));

  fitLocales(brand, patch);
}

function fitLocales(brand, patch) {
  const locales = brand.locales;
  if (!locales || typeof locales !== "object") return;
  for (const locale of Object.values(locales)) {
    if (!locale || typeof locale !== "object") continue;
    trim(locale.hours, patch.hours.length);
    trim(locale.menus, patch.menus.length);
    trim(locale.links, patch.links.length);
    if (Array.isArray(locale.facts)) {
      const facts = [];
      for (let index = 0; index < patch.facts.length; index += 1) {
        facts.push(typeof locale.facts[index] === "string" ? locale.facts[index] : patch.facts[index]);
      }
      locale.facts = facts;
    }
    if (Array.isArray(locale.menuGroups)) {
      const assigned = Array.isArray(brand.menuGroups) ? brand.menuGroups : [];
      const byId = new Map();
      for (const group of locale.menuGroups) {
        if (group && typeof group.id === "string" && group.id) byId.set(group.id, group);
      }
      locale.menuGroups = assigned.map((group, index) => {
        const previous = (group.id && byId.get(group.id)) || locale.menuGroups[index] || {};
        const previousItems = Array.isArray(previous.items) ? previous.items : [];
        const itemsById = new Map();
        for (const item of previousItems) {
          if (item && typeof item.id === "string" && item.id) itemsById.set(item.id, item);
        }
        const items = Array.isArray(group.items) ? group.items : [];
        return {
          ...previous,
          id: group.id || previous.id,
          items: items.map((item, itemIndex) => {
            const prior = (item.id && itemsById.get(item.id)) || previousItems[itemIndex] || {};
            return { ...prior, id: item.id || prior.id };
          }),
        };
      });
    }
  }
}

function invalid(patch, brand) {
  if (!patch || typeof patch !== "object") return "The details could not be saved.";
  if (badText(patch.name, 2, 80)) return "Enter the business name.";
  if (badText(patch.description, 10, 400)) return "Describe the business in one or two sentences.";
  if (badText(patch.about, 10, 800)) return "Enter the text guests should read.";
  if (badText(patch.street, 2, 120)) return "Enter the street address.";
  const existingCity = text(brand && brand.profile && brand.profile.address && brand.profile.address.addressLocality);
  // Linden and other older seeds omit city. A price-only save must not invent one.
  if (!(existingCity === "" && text(patch.city) === "") && badText(patch.city, 2, 60)) return "Enter the city.";
  if (patch.place && badText(patch.place, 2, 60)) return "The card location is too long.";
  if (patch.postalCode && !/^[0-9A-Za-z][0-9A-Za-z -]{2,9}$/.test(patch.postalCode)) return "Enter a postal code.";
  if (!validPhone(patch.phone)) return "Enter a phone number.";
  if (!Array.isArray(patch.hours) || patch.hours.length > 14) return "Too many opening hours.";
  for (const row of patch.hours) {
    if (!row || badText(row.label, 1, 40)) return "Each opening-hours row needs a label.";
    if (!Array.isArray(row.days) || !row.days.length || row.days.length > 7) return "Choose at least one day.";
    const seen = new Set();
    for (const day of row.days) {
      if (!Number.isInteger(day) || day < 0 || day > 6 || seen.has(day)) return "Choose a valid day.";
      seen.add(day);
    }
    if (!validTime(row.open) || !validTime(row.close) || row.close <= row.open) {
      return "Enter an opening and a later closing time. Use 26:00 for 02:00 the next morning.";
    }
  }
  if (!Array.isArray(patch.menus) || patch.menus.length > 8) return "Too many menu links.";
  for (const item of patch.menus) {
    if (!item || badText(item.title, 1, 80)) return "Each menu link needs a title.";
    if (item.detail && badText(item.detail, 1, 120)) return "The menu link detail is too long.";
    if (item.href && !https(item.href)) return "Menu links have to start with https://.";
  }
  if (!Array.isArray(patch.groups) || patch.groups.length > 8) return "Too many menu groups.";
  for (const group of patch.groups) {
    if (!group || badText(group.title, 1, 60)) return "Each menu group needs a title.";
    if (group.note && badText(group.note, 1, 80)) return "The menu note is too long.";
    if (!Array.isArray(group.items) || !group.items.length || group.items.length > 40) return "Add a dish, or remove the empty group.";
    for (const item of group.items) {
      if (!item || badText(item.name, 1, 80)) return "Each dish needs a name.";
      if (item.detail && badText(item.detail, 1, 120)) return "A dish detail is too long.";
      if (item.price && badText(item.price, 1, 24)) return "A price is too long.";
    }
  }
  if (!Array.isArray(patch.facts) || patch.facts.length > 12) return "Too many details.";
  for (const fact of patch.facts) if (badText(fact, 1, 40)) return "Each detail has to be 40 characters or less.";
  if (!Array.isArray(patch.links) || patch.links.length > 8) return "Too many links.";
  for (const link of patch.links) {
    if (!link || badText(link.label, 1, 40) || !https(link.href)) return "Each link needs a name and an https address.";
  }
  return "";
}

function badText(value, min, max) {
  return typeof value !== "string" || value.length < min || value.length > max || /[\u0000-\u001f]/.test(value);
}

function validPhone(value) {
  if (typeof value !== "string" || !/^[0-9+() ./-]{6,24}$/.test(value)) return false;
  const digits = value.replace(/\D/g, "").length;
  return digits >= 6 && digits <= 15;
}

function validTime(value) {
  return typeof value === "string" && /^(?:[01]\d|2[0-6]):[0-5]\d$/.test(value);
}

function https(value) {
  if (typeof value !== "string" || value.length > 400 || /\s/.test(value)) return false;
  try {
    const url = new URL(value);
    return url.protocol === "https:" && !url.username && !url.password && Boolean(url.hostname);
  } catch (error) {
    return false;
  }
}

function findById(rows, id) {
  if (!id || !Array.isArray(rows)) return null;
  return rows.find((row) => row && row.id === id) || null;
}

function groupId(title, used) {
  const base = title
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-|-$/g, "")
    .slice(0, 24) || "group";
  let id = base;
  let number = 2;
  while (used.has(id)) {
    id = `${base}-${number}`;
    number += 1;
  }
  used.add(id);
  return id;
}

function objectAt(list, index) {
  const value = list[index];
  return value && typeof value === "object" ? value : {};
}

function trim(list, length) {
  if (Array.isArray(list) && list.length > length) list.length = length;
}

function text(value) {
  return typeof value === "string" ? value : "";
}

function fail(message) {
  console.error(message);
  process.exit(1);
}
