import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const checker = path.join(here, "search-check.mjs");

function run(root) {
  return spawnSync(process.execPath, [checker, "--root", root], { encoding: "utf8" });
}

const live = run(here);
assert.equal(live.status, 0, live.stderr || live.stdout);
assert.match(live.stdout, /search check passed/);

const fixture = fs.mkdtempSync(path.join(os.tmpdir(), "karte-search-"));
fs.mkdirSync(path.join(fixture, "places", "broken"), { recursive: true });
fs.writeFileSync(path.join(fixture, "site.json"), JSON.stringify({ origin: "https://karte.ge" }));
fs.writeFileSync(
  path.join(fixture, "sitemap.xml"),
  `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n</urlset>\n`
);
fs.writeFileSync(
  path.join(fixture, "places", "broken", "index.html"),
  `<!DOCTYPE html><html><head>
  <link rel="canonical" href="https://karte.ge/places/wrong/" />
  <meta name="robots" content="index,follow" />
  <p>We guarantee a ranking and an AI placement.</p>
  </head><body></body></html>`
);
const broken = run(fixture);
assert.notEqual(broken.status, 0);
assert.match(broken.stderr, /\/places\/broken\//);
assert.match(broken.stderr, /canonical/);
assert.match(broken.stderr, /sitemap/);
assert.match(broken.stderr, /structured data/);
assert.match(broken.stderr, /ranking or AI placement/);
fs.rmSync(fixture, { recursive: true, force: true });
console.log("search check fixture named the affected route");
