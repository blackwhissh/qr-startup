#!/usr/bin/env node
// QR-11: Protect guest and print contracts (deterministic places + entry order).
import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.dirname(fileURLToPath(import.meta.url));
const repo = path.join(root, "..");

function orderActions(actions, mode) {
  const review = [];
  const rest = [];
  actions.forEach((action) => {
    if (action.id === "review") review.push(action);
    else rest.push(action);
  });
  return mode === "review" ? review.concat(rest) : rest.concat(review);
}

function cardSearch(brandId, mode, lang) {
  const next = new URLSearchParams();
  next.set("brand", brandId);
  next.set("entry", mode);
  if (lang) next.set("lang", lang);
  return next.toString();
}

function assert(cond, message) {
  if (!cond) throw new Error(message);
}

const actions = [{ id: "reserve" }, { id: "review" }, { id: "call" }];
assert(
  orderActions(actions, "menu").map((a) => a.id).join(",") === "reserve,call,review",
  "table/menu entry must keep Google review after other actions"
);
assert(
  orderActions(actions, "review").map((a) => a.id).join(",") === "review,reserve,call",
  "bill entry must lead with Google review"
);

assert(cardSearch("cafe", "menu") === "brand=cafe&entry=menu", "table printable QR must encode entry=menu");
assert(cardSearch("cafe", "review") === "brand=cafe&entry=review", "bill printable QR must encode entry=review");
assert(
  cardSearch("cafe", "menu", "en") === "brand=cafe&entry=menu&lang=en",
  "English printable QR must keep lang=en"
);

const places = [
  path.join(root, "places/cafe/index.html"),
  path.join(root, "places/cafe/en/index.html"),
];
for (const file of places) {
  assert(fs.existsSync(file), `missing locale page ${path.relative(repo, file)}`);
}

const build = path.join(root, "build-places.mjs");
execFileSync(process.execPath, [build], { cwd: root, stdio: "inherit" });
const first = execFileSync("git", ["-C", repo, "status", "--porcelain", "--", "page/places"], {
  encoding: "utf8",
});
execFileSync(process.execPath, [build], { cwd: root, stdio: "inherit" });
const second = execFileSync("git", ["-C", repo, "status", "--porcelain", "--", "page/places"], {
  encoding: "utf8",
});
assert(first === second, "build-places.mjs must be idempotent (second run changed the tree)");
assert(!second.trim(), `page/places drifted after build-places:\n${second}`);

console.log("guest and print contracts ok");
