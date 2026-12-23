import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { fileURLToPath } from "node:url";

const root = path.dirname(fileURLToPath(import.meta.url));
const sandbox = { window: {}, console, Intl, Date };
vm.createContext(sandbox);
vm.runInContext(fs.readFileSync(path.join(root, "js/menu-schedule.js"), "utf8"), sandbox);
vm.runInContext(fs.readFileSync(path.join(root, "brands/service-menu.js"), "utf8"), sandbox);
const brand = sandbox.window.BRAND;
const resolve = sandbox.window.resolveServiceMenu;

function titles(iso) {
  return resolve(brand, new Date(iso)).map((group) => group.title).join("|");
}

assert.equal(titles("2026-12-19T09:59:00Z"), "Frühstück");
assert.equal(titles("2026-12-19T10:00:00Z"), "Mittag");
assert.equal(titles("2026-12-19T11:30:00Z"), "Suppenzeit");
assert.equal(titles("2026-12-19T13:00:00Z"), "Mittag");
assert.equal(titles("2026-12-20T11:30:00Z"), "Mittag");
assert.equal(titles("2026-12-19T23:30:00Z"), "Nachtkarte");
assert.equal(titles("2026-12-20T00:30:00Z"), "Nachtkarte");
assert.equal(titles("2026-12-20T01:00:00Z"), "Ganztags");
assert.equal(titles("2026-05-01T10:30:00Z"), "Mittag|Spargel");
assert.equal(titles("2026-07-01T10:30:00Z"), "Mittag");

const cafe = { window: {}, console };
vm.createContext(cafe);
vm.runInContext(fs.readFileSync(path.join(root, "js/menu-schedule.js"), "utf8"), cafe);
vm.runInContext(fs.readFileSync(path.join(root, "brands/cafe.js"), "utf8"), cafe);
assert.equal(cafe.window.resolveServiceMenu(cafe.window.BRAND, new Date()).length > 0, true);
assert.equal(cafe.window.BRAND.menuSchedule, undefined);

console.log("service menu fixtures ok");
