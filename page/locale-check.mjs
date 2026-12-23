import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const catalog = JSON.parse(readFileSync(new URL("./i18n/messages.json", import.meta.url), "utf8"));
const desk = JSON.parse(
  readFileSync(new URL("../services/desk/src/main/resources/i18n/messages.json", import.meta.url), "utf8"),
);
assert.deepEqual(Object.keys(catalog).sort(), Object.keys(desk).sort());
for (const [key, row] of Object.entries(catalog)) {
  assert.deepEqual(Object.keys(row).sort(), ["de", "en", "ka"], key);
  for (const lang of ["de", "en", "ka"]) {
    assert.equal(typeof row[lang], "string");
    assert.ok(row[lang].trim(), `${key} ${lang}`);
    assert.equal(row[lang], desk[key][lang], `${key} ${lang}`);
  }
}
assert.equal(catalog["guest.menu"].ka, "მენიუ");
assert.notEqual(catalog["guest.menu"].ka, catalog["guest.menu"].de);
console.log("locale catalog parity ok");
