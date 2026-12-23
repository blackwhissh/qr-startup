import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";
import { formatMarketAddress, localClock, resolveMarket } from "./market.mjs";

const root = path.dirname(fileURLToPath(import.meta.url));

function loadFixture(name) {
  const sandbox = { window: {}, console };
  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(path.join(root, "brands/fixtures", name), "utf8"), sandbox, { filename: name });
  return sandbox.window.BRAND;
}

const berlin = loadFixture("berlin-cafe.js");
const tbilisi = loadFixture("tbilisi-cafe.js");
const unknown = loadFixture("unknown-market.js");

const de = resolveMarket(berlin);
const ge = resolveMarket(tbilisi);
const other = resolveMarket(unknown);

assert.equal(de.currency, "EUR");
assert.equal(de.language, "de");
assert.equal(de.timezone, "Europe/Berlin");
assert.equal(formatMarketAddress(berlin, de), "Marktplatz 1, 57072 Siegen");
assert.equal(berlin.menuGroups[0].items[0].price.includes("€"), true);

assert.equal(ge.currency, "GEL");
assert.equal(ge.language, "ka");
assert.equal(ge.timezone, "Asia/Tbilisi");
assert.equal(formatMarketAddress(tbilisi, ge), "Stalini 4, Gori");
assert.equal(tbilisi.menuGroups[0].items[0].price.includes("₾"), true);

assert.equal(other.fallback, true);
assert.equal(other.currency, "");
assert.equal(other.timezone, "UTC");
assert.equal(formatMarketAddress(unknown, other), "Harbor Road 9");

const beforeJump = localClock("Europe/Berlin", "2026-03-29T00:30:00Z");
const afterJump = localClock("Europe/Berlin", "2026-03-29T01:30:00Z");
const tbilisiSame = localClock("Asia/Tbilisi", "2026-03-29T01:30:00Z");
assert.equal(beforeJump.time, "01:30");
assert.equal(beforeJump.offset, "GMT+1");
assert.equal(afterJump.time, "03:30");
assert.equal(afterJump.offset, "GMT+2");
assert.equal(tbilisiSame.time, "05:30");
assert.equal(tbilisiSame.offset, "GMT+4");

function loadCafe() {
  const sandbox = { window: {}, console };
  vm.createContext(sandbox);
  vm.runInContext(fs.readFileSync(path.join(root, "brands/cafe.js"), "utf8"), sandbox, { filename: "cafe.js" });
  return sandbox.window.BRAND;
}
const cafe = loadCafe();
assert.equal(resolveMarket(cafe).currency, "EUR");

console.log("market fixtures ok");
