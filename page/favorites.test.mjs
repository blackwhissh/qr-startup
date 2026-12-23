import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";

const store = new Map();
const context = {
  window: {},
  Date,
  localStorage: {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: (key) => store.delete(key),
  },
};
context.window.localStorage = context.localStorage;
vm.createContext(context);
vm.runInContext(fs.readFileSync(new URL("./js/favorites.js", import.meta.url), "utf8"), context);

const favorites = context.window.KarteFavorites;
assert.equal(favorites.read(), null);
assert.equal(store.has("qr-visitor"), false);

favorites.optIn("cafe");
assert.equal(favorites.read().items.length, 0);
favorites.toggle("cafe", "espresso");
assert.equal(favorites.read().items.join(","), "espresso");
favorites.clear();
assert.equal(favorites.read(), null);
assert.equal(store.size, 0);

const expired = {
  optIn: true,
  brandId: "cafe",
  items: ["espresso"],
  expiresAt: Date.now() - 1,
};
store.set("qr-favorites", JSON.stringify(expired));
assert.equal(favorites.read(), null);
console.log("favorites acceptance ok");
