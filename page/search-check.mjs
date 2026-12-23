#!/usr/bin/env node
// QR-83: localized canonicals, sitemap coverage, indexing flags, and structured data.
// A failure names the affected route. This check does not promise ranking or AI placement.

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const rootArg = process.argv.indexOf("--root");
const root = rootArg > 0 ? process.argv[rootArg + 1] : path.dirname(fileURLToPath(import.meta.url));
const failures = [];

function fail(route, message) {
  failures.push(`${route}: ${message}`);
}

function read(file) {
  return fs.readFileSync(file, "utf8");
}

function walk(dir, found = []) {
  if (!fs.existsSync(dir)) return found;
  for (const name of fs.readdirSync(dir)) {
    const next = path.join(dir, name);
    if (fs.statSync(next).isDirectory()) walk(next, found);
    else if (name === "index.html") found.push(next);
  }
  return found;
}

function routeFor(file, placesDir) {
  const relative = path.relative(placesDir, path.dirname(file)).split(path.sep).join("/");
  return `/places/${relative}/`;
}

const origin = JSON.parse(read(path.join(root, "site.json"))).origin || "";
const placesDir = path.join(root, "places");
const sitemap = read(path.join(root, "sitemap.xml"));
const banned = /ranking guarantee|guaranteed ranking|AI placement|ai placement guarantee/i;

for (const file of walk(placesDir)) {
  const route = routeFor(file, placesDir);
  const html = read(file);
  const expected = origin ? `${origin}${route}` : route;
  const canonical = html.match(/<link rel="canonical" href="([^"]*)"/);
  if (!canonical || canonical[1] !== expected) {
    fail(route, `canonical is ${canonical ? canonical[1] : "missing"}, expected ${expected}`);
  }
  const robots = html.match(/<meta name="robots" content="([^"]*)"/);
  const indexable = robots && robots[1] === "index,follow";
  if (!robots || (robots[1] !== "index,follow" && robots[1] !== "noindex")) {
    fail(route, "robots flag is missing or unknown");
  }
  const listed = sitemap.includes(`<loc>${expected}</loc>`);
  if (indexable && !listed) fail(route, "indexable route is missing from the sitemap");
  if (robots && robots[1] === "noindex" && listed) fail(route, "noindex route is listed in the sitemap");
  const json = html.match(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/);
  if (!json) {
    fail(route, "structured data is missing");
  } else {
    try {
      const data = JSON.parse(json[1]);
      const graph = Array.isArray(data["@graph"]) ? data["@graph"] : [data];
      const place = graph.find((node) => node && node.url === expected);
      if (!place || !place["@type"]) fail(route, "structured data does not name this route");
    } catch {
      fail(route, "structured data is not valid JSON");
    }
  }
  if (banned.test(html)) fail(route, "page text promises a ranking or AI placement");
}

if (failures.length) {
  for (const line of failures) console.error(line);
  process.exit(1);
}
console.log(`search check passed for ${walk(placesDir).length} routes`);
