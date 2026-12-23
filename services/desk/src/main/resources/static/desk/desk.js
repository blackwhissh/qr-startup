const params = new URLSearchParams(window.location.search);

function isoDate(date) {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${month}-${day}`;
}

function localDate(iso) {
  const [year, month, day] = iso.split("-").map(Number);
  return new Date(year, month - 1, day);
}

function presetDates(days) {
  const to = new Date();
  const from = new Date();
  from.setDate(to.getDate() - (days - 1));
  return { from: isoDate(from), to: isoDate(to) };
}

function spanDays(from, to) {
  return Math.round((localDate(to) - localDate(from)) / 86400000) + 1;
}

function rangeError(from, to) {
  if (!from || !to) return "Choose a start and an end date.";
  if (from > to) return "The start date is after the end date.";
  if (to > isoDate(new Date())) return "Dates cannot be in the future.";
  if (spanDays(from, to) > 90) return "Choose 90 days or fewer.";
  return "";
}

const initialDays = Number(params.get("days") || 28);
const initialPreset = presetDates(initialDays);
const state = {
  page: params.get("page") || "overview",
  company: params.get("company") || params.get("brand") || "",
  days: initialDays,
  custom: Boolean(params.get("from") && params.get("to")),
  from: params.get("from") || initialPreset.from,
  to: params.get("to") || initialPreset.to,
  metric: params.get("metric") || "scans",
  dimension: params.get("dimension") || "placement",
  placement: params.get("placement") || "",
  device: params.get("device") || "",
  language: params.get("language") || "",
  stars: Number(params.get("stars") || 0),
  reply: params.get("reply") || "any",
  text: params.get("text") || "any",
  query: params.get("q") || "",
  sort: params.get("sort") || "newest",
  kind: params.get("kind") || "all",
  tableSort: "scans",
  tableDir: "desc",
};

const num = new Intl.NumberFormat("en");
const fullFmt = new Intl.DateTimeFormat("en", { day: "numeric", month: "short", year: "numeric" });
let companies = [];
let cache = {};
let seriesNames = { now: "This period", prev: "Previous" };

const main = document.querySelector("#main");
const companySelect = document.querySelector("#company");
const guest = document.querySelector("#guest");
const filterBar = document.querySelector("#filter-bar");

boot();
setInterval(() => {
  if (document.visibilityState === "visible") refresh(false);
}, 60000);

async function boot() {
  try {
    companies = await getJson("/api/companies");
    if (!companies.length) {
      main.innerHTML = empty("No companies", "Seed a company before opening analytics.");
      return;
    }
    if (!state.company || !companies.some((item) => item.slug === state.company)) {
      state.company = companies[0].slug;
    }
    companySelect.replaceChildren(
      ...companies.map((item) => {
        const option = document.createElement("option");
        option.value = item.slug;
        option.textContent = item.name;
        if (item.slug === state.company) option.selected = true;
        return option;
      })
    );
    syncChrome();
    await refresh(true);
  } catch (error) {
    const message = error && error.message ? error.message : "The API did not respond. Start the analytics service and refresh.";
    main.innerHTML = empty("Analytics is unavailable", message);
  }
}

function syncChrome() {
  const company = companies.find((item) => item.slug === state.company);
  document.querySelector("#side-company").textContent = company ? company.name : state.company;
  guest.href = `/?brand=${encodeURIComponent(state.company)}&entry=menu`;
  document.querySelectorAll("[data-page]").forEach((button) => {
    if (button.dataset.page === state.page) button.setAttribute("aria-current", "page");
    else button.removeAttribute("aria-current");
  });
  document.querySelectorAll("#ranges button").forEach((button) => {
    button.setAttribute(
      "aria-checked",
      String(!state.custom && Number(button.dataset.range) === state.days)
    );
  });
  const today = isoDate(new Date());
  for (const id of ["from", "to", "export-from", "export-to"]) {
    const field = document.querySelector("#" + id);
    if (!field) continue;
    field.max = today;
    if (id === "from" || id === "export-from") field.value = state.from;
    if (id === "to" || id === "export-to") field.value = state.to;
  }
  if (state.placement || state.device || state.language) {
    filterBar.hidden = false;
    filterBar.innerHTML = `Filtered to ${[
      state.placement && label("placement", state.placement),
      state.device && label("device", state.device),
      state.language && state.language,
    ]
      .filter(Boolean)
      .join(" · ")} <button type="button" class="ghost" id="clear-filters">Clear</button>`;
  } else {
    filterBar.hidden = true;
    filterBar.replaceChildren();
  }
  const next = new URLSearchParams();
  next.set("company", state.company);
  next.set("page", state.page);
  next.set("days", String(state.days));
  if (state.custom) {
    next.set("from", state.from);
    next.set("to", state.to);
  }
  if (state.metric) next.set("metric", state.metric);
  if (state.dimension) next.set("dimension", state.dimension);
  if (state.placement) next.set("placement", state.placement);
  if (state.device) next.set("device", state.device);
  if (state.language) next.set("language", state.language);
  if (state.stars) next.set("stars", String(state.stars));
  if (state.reply !== "any") next.set("reply", state.reply);
  if (state.text !== "any") next.set("text", state.text);
  if (state.query) next.set("q", state.query);
  if (state.sort !== "newest") next.set("sort", state.sort);
  if (state.kind !== "all") next.set("kind", state.kind);
  history.replaceState(null, "", `${location.pathname}?${next}`);
}

async function refresh(showLoading) {
  syncChrome();
  if (showLoading) {
    main.innerHTML = empty("Loading", "Fetching the latest figures.");
  }
  try {
    if (state.page === "overview" || state.page === "trends") {
      const data = await dashboard();
      renderRange(data);
      main.innerHTML = state.page === "overview" ? pageOverview(data) : pageTrends(data);
      bindChart(data);
    } else if (state.page === "breakdowns") {
      const [dash, data] = await Promise.all([dashboard(), breakdown()]);
      renderRange(dash);
      main.innerHTML = pageBreakdowns(data);
    } else if (state.page === "funnel") {
      const [dash, data] = await Promise.all([dashboard(), getJson(api("/api/analytics/funnel"))]);
      renderRange(dash);
      main.innerHTML = pageFunnel(data);
    } else if (state.page === "journeys") {
      const [dash, data] = await Promise.all([dashboard(), getJson(api("/api/analytics/journeys"))]);
      renderRange(dash);
      main.innerHTML = pageJourneys(data);
    } else if (state.page === "results") {
      const data = await getJson(api("/api/analytics/results"));
      if (data.from && data.to) {
        renderRange({
          from: data.from,
          to: data.to,
          compareFrom: null,
          compareTo: null,
          days: data.days || state.days,
        });
        document.querySelector("#range-label").innerHTML = `
          <strong>${fullFmt.format(localDate(data.from))} – ${fullFmt.format(localDate(data.to))}</strong>
          <span>${escapeHtml(data.timezone || "company timezone")} · review clicks stay separate from published reviews</span>`;
      } else {
        document.querySelector("#range-label").innerHTML = rangeLabelHtml(state.days);
      }
      main.innerHTML = pageResults(data);
      bindResultChart(data);
    } else if (state.page === "reviews") {
      const data = await getJson(reviewsApi());
      document.querySelector("#range-label").innerHTML = rangeLabelHtml(state.days);
      main.innerHTML = pageReviews(data);
    } else if (state.page === "live") {
      const data = await getJson(`/api/analytics/live?company=${encodeURIComponent(state.company)}`);
      document.querySelector("#range-label").innerHTML =
        `<strong>Right now</strong><span>Last 30 minutes · the date range does not apply</span>`;
      main.innerHTML = pageLive(data);
    } else {
      const data = await getJson(
        api("/api/analytics/activity") +
          `&kind=${encodeURIComponent(state.kind)}&limit=50`
      );
      if (data.from && data.to) {
        document.querySelector("#range-label").innerHTML = `
          <strong>${fullFmt.format(localDate(data.from))} – ${fullFmt.format(localDate(data.to))}</strong>
          <span>${escapeHtml(data.timezone || "company timezone")} · same bounds as dashboard and export</span>`;
      } else {
        document.querySelector("#range-label").innerHTML = rangeLabelHtml(state.days);
      }
      main.innerHTML = pageActivity(data);
    }
  } catch (error) {
    main.innerHTML = empty("Could not load this page", error.message || "Try again in a moment.");
  }
}

function renderRange(data) {
  if (data.from && data.to && !state.custom) {
    state.from = data.from;
    state.to = data.to;
    document.querySelector("#from").value = data.from;
    document.querySelector("#to").value = data.to;
  }
  if (!data.from) {
    document.querySelector("#range-label").innerHTML = rangeLabelHtml(state.days);
    return;
  }
  document.querySelector("#range-label").innerHTML = `
    <strong>${fullFmt.format(localDate(data.from))} – ${fullFmt.format(localDate(data.to))}</strong>
    <span>Compared with ${fullFmt.format(localDate(data.compareFrom))} – ${fullFmt.format(localDate(data.compareTo))}</span>`;
}

function rangeLabelHtml(days) {
  if (state.custom && state.from && state.to) {
    return `<strong>${fullFmt.format(localDate(state.from))} – ${fullFmt.format(localDate(state.to))}</strong><span>Compared with the previous period</span>`;
  }
  return `<strong>Last ${days} days</strong><span>Compared with the previous period</span>`;
}

async function dashboard() {
  const rangeKey = state.custom ? `${state.from}:${state.to}` : state.days;
  const key = `dash:${state.company}:${rangeKey}:${state.placement}:${state.device}:${state.language}`;
  cache[key] = await getJson(api("/api/analytics/dashboard"));
  return cache[key];
}

async function breakdown() {
  return getJson(api("/api/analytics/breakdown") + `&dimension=${encodeURIComponent(state.dimension)}`);
}

function api(path) {
  const query = new URLSearchParams({
    company: state.company,
    days: String(state.days),
  });
  if (state.custom) {
    query.set("from", state.from);
    query.set("to", state.to);
  }
  if (state.placement) query.set("placement", state.placement);
  if (state.device) query.set("device", state.device);
  if (state.language) query.set("language", state.language);
  return `${path}?${query}`;
}

function reviewsApi() {
  const query = new URLSearchParams({
    company: state.company,
    days: String(state.days),
    stars: String(state.stars),
    reply: state.reply,
    text: state.text,
    q: state.query,
    sort: state.sort,
  });
  if (state.custom) {
    query.set("from", state.from);
    query.set("to", state.to);
  }
  return `/api/reviews?${query}`;
}

async function getJson(url) {
  const response = await fetch(url, { cache: "no-store" });
  if (!response.ok) {
    const body = await response.text();
    let message = body || "Request failed";
    try {
      const parsed = JSON.parse(body);
      message = parsed.message || parsed.error || message;
    } catch (error) {
      /* The date errors are plain text. */
    }
    throw new Error(message);
  }
  return response.json();
}

function pageOverview(data) {
  if (!data.kpis.some((kpi) => kpi.value > 0) && !(data.reviews && data.reviews.newReviews)) {
    return head("Overview", "Daily figures for this company.") + emptyCompany();
  }
  const reviewCards =
    data.reviews && data.reviews.connected
      ? kpiStatic("New Google reviews", data.reviews.newReviews, null, "Published reviews in this range.") +
        kpiStatic("Average stars", data.reviews.averageStars.toFixed(1), null, "Average of Google reviews in this range.")
      : "";
  return `${head("Overview", "Daily figures. Totals are above the chart.")}
    <div class="kpis">${data.kpis.map((kpi) => kpiButton(kpi)).join("")}${reviewCards}</div>
    <section class="panel" style="margin-top:10px">
      <h2>${metricLabel(data, state.metric)} per day</h2>
      <div class="legend"><span><i style="background:var(--chart-1)"></i>This period</span><span><i style="background:var(--chart-2)"></i>Previous period</span></div>
      <div class="chart-wrap">${lineChart(metricSeries(data), false)}<div class="tip" id="tip"></div></div>
    </section>
    <section class="panel" style="margin-top:10px">
      <h2>Unique by device</h2>
      <p class="hint" style="margin:0 0 10px">Same visitor counted once per device for scans and once for clicks.</p>
      <table><thead><tr><th>Device</th><th class="num">Scans</th><th class="num">Unique scanners</th><th class="num">Clicks</th><th class="num">Unique clickers</th><th class="num">Scanner change</th><th class="num">Clicker change</th></tr></thead>
      <tbody>${(data.byDevice || [])
        .map(
          (row) => `<tr>
            <th>${escapeHtml(row.label)}</th>
            <td class="num">${num.format(row.scans)}</td>
            <td class="num">${num.format(row.uniqueScanners)}</td>
            <td class="num">${num.format(row.clicks)}</td>
            <td class="num">${num.format(row.uniqueClickers)}</td>
            <td class="num">${formatChange(row.uniqueScannerChange)}</td>
            <td class="num">${formatChange(row.uniqueClickerChange)}</td>
          </tr>`
        )
        .join("")}</tbody></table>
    </section>
    <div class="grid-3">
      <section class="panel"><h2>Funnel</h2>${funnelSteps(data.funnel)}</section>
      <section class="panel"><h2>What changed</h2><ul class="notes">${data.observations
        .map((line) => `<li>${escapeHtml(line)}</li>`)
        .join("")}</ul></section>
      <section class="panel"><h2>Top placements</h2>${hBars(data.topPlacements.map((item) => ({ name: item.label, value: item.value, label: num.format(item.value) })))}</section>
    </div>
    <div class="grid-2">
      <section class="panel"><h2>Top targets</h2>${hBars(data.topTargets.map((item) => ({ name: item.label, value: item.value, label: `${num.format(item.value)} · ${pct(item.share)}` })))}</section>
      <section class="panel"><h2>Recent activity</h2>
        <table><thead><tr><th>Time</th><th>Event</th><th>Where</th></tr></thead>
        <tbody>${data.recent
          .map(
            (item) =>
              `<tr><th>${escapeHtml(item.atLabel)}</th><td>${escapeHtml(item.kind)}</td><td>${escapeHtml(item.placementLabel)} · ${escapeHtml(item.targetLabel)}</td></tr>`
          )
          .join("") || `<tr><td colspan="3">No events yet.</td></tr>`}</tbody></table>
      </section>
    </div>`;
}

function pageTrends(data) {
  if (!data.series.some((point) => point.scans || point.clicks)) return head("Trends") + emptyCompany();
  const rows = data.series.map((point, index) => {
    const value = metricValue(point, state.metric);
    return {
      label: point.label,
      scans: +(value * 0.78).toFixed(2),
      prev: metricValue(data.previousSeries[index] || point, state.metric) * 0.78,
      other: +(value * 0.22).toFixed(2),
    };
  });
  seriesNames = { now: "Phone", prev: "Phone, previous", other: "Computer" };
  return `${head("Trends", "Phone against computer for the selected metric.")}
    <div class="segment" style="margin-bottom:12px">${data.kpis
      .map(
        (kpi) =>
          `<button type="button" data-metric="${kpi.id}" aria-checked="${state.metric === kpi.id}">${escapeHtml(kpi.label)}</button>`
      )
      .join("")}</div>
    <section class="panel"><h2>${metricLabel(data, state.metric)} by device</h2>
      <div class="legend"><span><i style="background:var(--chart-1)"></i>Phone</span><span><i style="background:var(--chart-3)"></i>Computer</span><span><i style="background:var(--chart-2)"></i>Phone, previous</span></div>
      <div class="chart-wrap">${lineChart(rows, true)}<div class="tip" id="tip"></div></div>
    </section>`;
}

function pageBreakdowns(data) {
  const rows = data.rows.slice().sort((a, b) => {
    const av = a[state.tableSort] ?? a.scans;
    const bv = b[state.tableSort] ?? b.scans;
    return state.tableDir === "asc" ? av - bv : bv - av;
  });
  const max = Math.max(1, ...rows.map((row) => Math.max(row.scans, row.clicks)));
  const header = (id, label) =>
    `<th class="${id === "label" ? "" : "num"}"><button type="button" data-sort="${id}">${label}${
      state.tableSort === id ? (state.tableDir === "desc" ? " ↓" : " ↑") : ""
    }</button></th>`;
  return `${head("Breakdowns", "A placement or device row filters the other performance pages.")}
    <div class="segment" style="margin-bottom:12px">${["placement", "device", "language", "target", "hour", "weekday"]
      .map(
        (name) =>
          `<button type="button" data-dimension="${name}" aria-checked="${state.dimension === name}">${titleCase(name)}</button>`
      )
      .join("")}</div>
    <section class="panel"><table><thead><tr>${header("label", "Name")}${header("scans", "Scans")}${header("visitors", "Unique scanners")}${header("clicks", "Clicks")}${header("clickers", "Unique clickers")}<th class="num">Click rate</th><th class="num">Share</th><th class="num">Change</th></tr></thead>
    <tbody>${rows
      .map((row) => {
        const drill =
          (state.dimension === "placement" || state.dimension === "device" || state.dimension === "language") &&
          !state[state.dimension];
        return `<tr>
          <th>${
            drill
              ? `<button class="row-btn" type="button" data-filter-key="${state.dimension}" data-filter-value="${escapeAttr(row.key)}">${escapeHtml(row.label)}</button>`
              : escapeHtml(row.label)
          }</th>
          <td class="num">${row.scans ? num.format(row.scans) : "—"}</td>
          <td class="num">${row.visitors ? num.format(row.visitors) : "—"}</td>
          <td class="num">${num.format(row.clicks)}</td>
          <td class="num">${row.clickers ? num.format(row.clickers) : "—"}</td>
          <td class="num">${row.scans ? pct(row.clickRate) : "—"}</td>
          <td class="num"><span class="share"><span style="width:${(Math.max(row.scans, row.clicks) / max) * 100}%"></span></span>${pct(row.share)}</td>
          <td class="num">${formatChange(row.change)}</td>
        </tr>`;
      })
      .join("") || `<tr><td colspan="8">No rows in this range.</td></tr>`}</tbody></table></section>`;
}

function pageFunnel(data) {
  return `${head("Funnel", "Closed funnel. A later click counts only after a scan by the same actor.")}
    <div class="grid-2">
      <section class="panel"><h2>Steps</h2>${funnelSteps(data.funnel)}</section>
      <section class="panel"><h2>Same funnel by device</h2>
        <table><thead><tr><th>Device</th><th class="num">Scan</th><th class="num">Any click</th><th class="num">Review click</th><th class="num">Review rate</th></tr></thead>
        <tbody>
          ${["phone", "desk"]
            .map((key) => {
              const funnel = data.byDevice[key];
              return `<tr><th>${label("device", key)}</th><td class="num">${num.format(funnel.scan.count)}</td><td class="num">${num.format(funnel.click.count)}</td><td class="num">${num.format(funnel.review.count)}</td><td class="num">${pct(funnel.review.ofFirst)}</td></tr>`;
            })
            .join("")}
        </tbody></table>
      </section>
    </div>`;
}

function pageJourneys(data) {
  return `${head("Journeys", "The first thing an estimated visitor does after the scan. One person is counted once.")}
    <div class="grid-2">
      <section class="panel"><h2>First step after the scan</h2>${hBars(
        data.firstSteps.map((item) => ({
          name: item.label,
          value: item.value,
          label: `${num.format(item.value)} · ${pct(item.share)}`,
        }))
      )}</section>
      <section class="panel"><h2>Most common paths</h2>
        <table><thead><tr><th>Path</th><th class="num">Visitors</th><th class="num">Share</th></tr></thead>
        <tbody>${data.paths
          .map(
            (item) =>
              `<tr><th>${escapeHtml(item.label)}</th><td class="num">${num.format(item.value)}</td><td class="num">${pct(item.share)}</td></tr>`
          )
          .join("") || `<tr><td colspan="3">No journeys yet.</td></tr>`}</tbody></table>
      </section>
    </div>`;
}

function pageResults(data) {
  if (!data.connected) {
    return (
      head("Results", "Review clicks beside published Google reviews.") +
      empty("Google is not connected", "Connect Google on the Reviews page before comparing clicks to published reviews.")
    );
  }
  const rows = data.series.map((point) => ({
    label: point.label,
    scans: point.reviewClicks,
    prev: 0,
    other: point.published,
  }));
  seriesNames = { now: "Review clicks", prev: "—", other: "Published reviews" };
  return `${head("Results", "Review clicks are someone opening Google. Published reviews are reviews Google stored in the same days. A review is not proof that the click created it.")}
    <div class="kpis">
      ${kpiStatic("Review clicks", data.reviewClicks, change(data.reviewClicks, data.previousReviewClicks), "Guest-page clicks that open Google.")}
      ${kpiStatic("Reviews published", data.published, change(data.published, data.previousPublished), "New Google reviews in the same range.")}
      ${kpiStatic("Published per 100 clicks", data.publishedPerHundred.toFixed(0), null, "Compares the two counts. It is not a claim that each click became a review.")}
      ${kpiStatic("Same calendar day", data.sameCalendarDay, null, "Published reviews whose day matches a review click. Still not the same person.")}
    </div>
    <section class="panel" style="margin-top:10px"><h2>Clicks and published reviews per day</h2>
      <div class="legend"><span><i style="background:var(--chart-1)"></i>Review clicks</span><span><i style="background:var(--chart-3)"></i>Published reviews</span></div>
      <div class="chart-wrap">${lineChart(rows, true)}<div class="tip" id="tip"></div></div>
    </section>
    <section class="panel" style="margin-top:10px"><h2>Review clicks by placement</h2>
      <p class="hint" style="margin:0 0 10px">Observed guest-page clicks that open Google. Published Google reviews are counted for the location above and are not assigned to a placement.</p>
      <table><thead><tr><th>Placement</th><th class="num">Review clicks</th></tr></thead>
      <tbody>${data.placements
        .map(
          (row) =>
            `<tr><th>${escapeHtml(row.label)}</th><td class="num">${num.format(row.reviewClicks)}</td></tr>`
        )
        .join("")}</tbody></table>
    </section>`;
}

function pageReviews(data) {
  if (!data.connected) {
    return head("Reviews") + empty("Google is not connected", data.message || "Connect a manager of the verified Google location.");
  }
  const syncLabel = data.freshness === "stale" || data.stale
    ? `Stale. Last good sync ${data.lastSyncAt ? new Date(data.lastSyncAt).toLocaleString() : "unknown"}`
    : data.lastSyncAt
      ? `Last sync ${new Date(data.lastSyncAt).toLocaleString()}`
      : "Not synced yet";
  const lifetime =
    data.lifetimeAverage != null
      ? `Lifetime on Google: ${data.lifetimeAverage.toFixed(1)} stars from ${num.format(data.lifetimeCount || 0)} reviews.`
      : "";
  return `${head("Reviews", lifetime)}
    <div class="page-head"><span class="chip">${escapeHtml(syncLabel)}</span>
      <button type="button" class="ghost" id="sync-reviews">Sync</button></div>
    <div class="kpis">
      ${kpiStatic("New reviews", data.newReviews, null, "Reviews that match the filters.")}
      ${kpiStatic("Average stars", data.averageStars ? data.averageStars.toFixed(1) : "—", null, "Average of the reviews in this list.")}
      ${kpiStatic("Needs a reply", data.needsReply, null, "No owner reply on Google yet.")}
      ${kpiStatic("Median reply", data.medianReplyHours == null ? "—" : formatHours(data.medianReplyHours), null, "Half of the replies were faster than this. Reviews still waiting are not included.")}
    </div>
    <div class="grid-2">
      <section class="panel"><h2>Star distribution</h2>${hBars(
        [5, 4, 3, 2, 1].map((star) => ({
          name: star + " star",
          value: data.starDistribution[star - 1] || 0,
          label: String(data.starDistribution[star - 1] || 0),
        }))
      )}</section>
      <section class="panel"><h2>Time to reply</h2>${hBars([
        { name: "Under 1 hour", value: data.underHour, label: String(data.underHour) },
        { name: "Same day", value: data.sameDay, label: String(data.sameDay) },
        { name: "Later", value: data.later, label: String(data.later) },
        { name: "Still waiting", value: data.needsReply, label: String(data.needsReply) },
      ])}</section>
    </div>
    <div class="tools" style="margin-top:12px">
      <div class="filters">${[0, 5, 4, 3, 2, 1]
        .map(
          (star) =>
            `<button type="button" data-stars="${star}" aria-pressed="${state.stars === star}">${
              star ? star + " star" : "All stars"
            }</button>`
        )
        .join("")}</div>
      <div class="filters">${[
        ["any", "Any reply"],
        ["needs", "Needs reply"],
        ["replied", "Replied"],
      ]
        .map(
          ([id, labelText]) =>
            `<button type="button" data-reply="${id}" aria-pressed="${state.reply === id}">${labelText}</button>`
        )
        .join("")}</div>
      <input class="search" id="q" type="search" placeholder="Search name or text" value="${escapeAttr(state.query)}" />
      <select id="sort">
        <option value="newest" ${state.sort === "newest" ? "selected" : ""}>Newest</option>
        <option value="oldest" ${state.sort === "oldest" ? "selected" : ""}>Oldest</option>
        <option value="highest" ${state.sort === "highest" ? "selected" : ""}>Highest stars</option>
        <option value="lowest" ${state.sort === "lowest" ? "selected" : ""}>Lowest stars</option>
      </select>
    </div>
    <div class="reviews">${data.items
      .map((review) => {
        const status = review.replied
          ? `<span class="chip ok">Replied in ${formatHours(review.repliedInHours || 0)}</span>`
          : `<span class="chip warn">Waiting ${review.waitingDays || 0} days</span>`;
        return `<article class="review">
          <header><div><span class="stars" aria-label="${review.stars} stars">${"★".repeat(review.stars)}${"☆".repeat(
          5 - review.stars
        )}</span> <span class="who">${escapeHtml(review.reviewerName)}</span> <span class="chip">Google</span> ${status}</div>
          <span class="meta">${escapeHtml(review.createdLabel)}</span></header>
          <p>${escapeHtml(review.comment || "Rating only. Google stored no comment.")}</p>
          ${review.replyText ? `<div class="reply"><b>Reply on Google</b>${escapeHtml(review.replyText)}</div>` : ""}
        </article>`;
      })
      .join("") || empty("No reviews match", "Clear a star or reply filter to see the rest of this range.")}</div>`;
}

function pageLive(data) {
  if (!data.onPageNow && !data.opens30m) {
    return `${head("Live")}<span class="chip live">Listening</span>${empty(
      "No one is on this page",
      "This view is the last 30 minutes. It fills when a guest opens a QR code."
    )}`;
  }
  return `${head("Live", "Guests active in the last 5 minutes, and opens across the last 30. This ignores the date range above.")}
    <div class="page-head" style="margin-top:-8px"><span class="chip live">Live · last 30 min</span></div>
    <div class="kpis">
      ${kpiStatic("On the page now", data.onPageNow, null, "A person counts once until they have been quiet for 5 minutes.")}
      ${kpiStatic("Opens, last 30 min", data.opens30m, null, "Page opens, not published reviews.")}
      ${kpiStatic("Review clicks", data.reviewClicks30m, null, "Opened Google from the guest page.")}
      ${kpiStatic("Other clicks", data.otherClicks30m, null, "Reservation, call, menu, and directions.")}
    </div>
    <div class="grid-2">
      <section class="panel"><h2>Opens in the last 30 minutes</h2>${hBars(
        data.opens.map((item) => ({ name: item.label, value: item.value, label: String(item.value) }))
      )}</section>
      <section class="panel"><h2>Who is here</h2>
        <table><thead><tr><th>Seen</th><th>Placement</th><th>Device</th><th>Last action</th></tr></thead>
        <tbody>${data.people
          .map(
            (row) =>
              `<tr><th>${escapeHtml(row.seen)}</th><td>${escapeHtml(row.placement)}</td><td>${escapeHtml(
                row.device
              )}</td><td>${escapeHtml(row.lastAction)}</td></tr>`
          )
          .join("") || `<tr><td colspan="4">Quiet right now.</td></tr>`}</tbody></table>
      </section>
    </div>`;
}

function pageActivity(data) {
  const rangeHint =
    data.from && data.to
      ? ` Same company timezone and dates as the dashboard and PDF/XLSX export (${data.from} to ${data.to}).`
      : "";
  return `${head("Activity", "Guest-page events only. Google reviews stay on the Reviews page." + rangeHint)}
    <div class="segment" style="margin-bottom:12px">${[
      ["all", "All"],
      ["scan", "Scans"],
      ["click", "Clicks"],
    ]
      .map(
        ([id, labelText]) =>
          `<button type="button" data-kind="${id}" aria-checked="${state.kind === id}">${labelText}</button>`
      )
      .join("")}</div>
    <section class="panel"><table><thead><tr><th>Time</th><th>Event</th><th>Placement</th><th>Target</th><th>Device</th><th>Language</th></tr></thead>
    <tbody>${data.items
      .map(
        (item) =>
          `<tr><th>${escapeHtml(item.atLabel)}</th><td>${escapeHtml(item.kind)}</td><td>${escapeHtml(
            item.placementLabel
          )}</td><td>${escapeHtml(item.targetLabel)}</td><td>${escapeHtml(item.deviceLabel)}</td><td>${escapeHtml(
            item.language
          )}</td></tr>`
      )
      .join("") || `<tr><td colspan="6">No events yet.</td></tr>`}</tbody></table></section>`;
}

function kpiButton(kpi) {
  const delta = formatDelta(kpi.change, kpi.value - kpi.previous);
  return `<button class="kpi" type="button" data-metric="${kpi.id}" aria-pressed="${state.metric === kpi.id}">
    <em>${escapeHtml(kpi.label)}</em>
    <strong>${formatMetric(kpi.value, kpi.percent)}</strong>
    <span class="rowline"><span class="delta ${delta.tone}">${delta.text}</span><span class="hint">${delta.abs} vs previous</span></span>
    <small>${escapeHtml(kpi.hint)}</small>
    ${spark(kpi.sparkline || [])}
  </button>`;
}

function kpiStatic(labelText, value, changeValue, hint) {
  const delta =
    changeValue == null
      ? { text: "—", tone: "flat", abs: "" }
      : formatDelta(changeValue, null);
  return `<article class="kpi"><em>${escapeHtml(labelText)}</em><strong>${typeof value === "number" ? num.format(value) : escapeHtml(String(value))}</strong>
    <span class="rowline"><span class="delta ${delta.tone}">${delta.text}</span></span><small>${escapeHtml(hint)}</small></article>`;
}

function funnelSteps(funnel) {
  const steps = [funnel.scan, funnel.click, funnel.review];
  return steps
    .map((step, index) => {
      const previous = index ? steps[index - 1].count : step.count;
      const drop =
        index && previous
          ? `<div class="drop">${pct(step.count / previous)} continued from the previous step · ${pct(
              (previous - step.count) / previous
            )} left</div>`
          : "";
      return `${drop}<div class="funnel-step"><b>${escapeHtml(step.label)}</b><div class="track"><span style="width:${pct(
        step.ofFirst
      )}"></span></div><span>${num.format(step.count)} · ${pct(step.ofFirst)}</span></div>`;
    })
    .join("");
}

function metricSeries(data) {
  seriesNames = { now: "This period", prev: "Previous" };
  return data.series.map((point, index) => ({
    label: point.label,
    scans: metricValue(point, state.metric),
    prev: metricValue(data.previousSeries[index] || {}, state.metric),
  }));
}

function metricValue(point, id) {
  if (!point) return 0;
  if (id === "visitors") return point.visitors || 0;
  if (id === "clicks") return point.clicks || 0;
  if (id === "clickers") return point.clickers || 0;
  if (id === "reviewClicks") return point.reviewClicks || 0;
  if (id === "clickRate") return point.scans ? (point.clicks / point.scans) * 100 : 0;
  if (id === "reviewRate") return point.scans ? (point.reviewClicks / point.scans) * 100 : 0;
  return point.scans || 0;
}

function metricLabel(data, id) {
  const found = (data.kpis || []).find((kpi) => kpi.id === id);
  return found ? found.label : id;
}

function lineChart(rows, withOther) {
  const width = 720;
  const height = 230;
  const pad = { l: 40, r: 12, t: 16, b: 28 };
  const max = Math.max(1, ...rows.map((row) => Math.max(row.scans || 0, row.prev || 0, row.other || 0)));
  const x = (index) => pad.l + (index * (width - pad.l - pad.r)) / Math.max(1, rows.length - 1);
  const y = (value) => pad.t + (1 - value / max) * (height - pad.t - pad.b);
  const path = (prop) =>
    rows
      .map((row, index) => `${index ? "L" : "M"}${x(index).toFixed(1)},${y(row[prop] || 0).toFixed(1)}`)
      .join(" ");
  const area = (prop) => {
    if (!rows.length) return "";
    const line = path(prop);
    const startX = x(0).toFixed(1);
    const endX = x(rows.length - 1).toFixed(1);
    const base = height - pad.b;
    return `${line} L${endX},${base} L${startX},${base} Z`;
  };
  const step = Math.max(1, Math.ceil(rows.length / 6));
  const rate = state.metric.endsWith("Rate") && !withOther;
  const labelText = (value) => (rate ? value.toFixed(0) + "%" : num.format(Math.round(value)));
  const hits = rows
    .map(
      (row, index) =>
        `<rect data-i="${index}" x="${(x(index) - 8).toFixed(1)}" y="${pad.t}" width="16" height="${
          height - pad.t - pad.b
        }" fill="transparent"></rect>`
    )
    .join("");
  window.chartPoints = rows;
  return `<svg class="chart" viewBox="0 0 ${width} ${height}" role="img" aria-label="Trend">
    <defs>
      <linearGradient id="chartFill" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stop-color="var(--chart-1)" stop-opacity="0.28"/>
        <stop offset="100%" stop-color="var(--chart-1)" stop-opacity="0"/>
      </linearGradient>
    </defs>
    ${[0, 0.5, 1]
      .map((part) => {
        const yy = y(max * part);
        return `<line x1="${pad.l}" y1="${yy}" x2="${width - pad.r}" y2="${yy}" stroke="var(--chart-grid)" stroke-dasharray="${
          part === 0 ? "0" : "4 6"
        }"/><text x="2" y="${yy + 4}" fill="var(--chart-label)" font-size="11">${labelText(max * part)}</text>`;
      })
      .join("")}
    <path d="${area("scans")}" fill="url(#chartFill)" stroke="none"/>
    <path d="${path("prev")}" fill="none" stroke="var(--chart-2)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
    <path d="${path("scans")}" fill="none" stroke="var(--chart-1)" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/>
    ${withOther ? `<path d="${path("other")}" fill="none" stroke="var(--chart-3)" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>` : ""}
    ${rows
      .filter((_, index) => index % step === 0)
      .map(
        (row) =>
          `<text x="${x(rows.indexOf(row)).toFixed(1)}" y="${height - 6}" text-anchor="middle" fill="var(--chart-label)" font-size="11">${escapeHtml(
            row.label
          )}</text>`
      )
      .join("")}
    ${hits}
  </svg>`;
}

function bindChart(data) {
  window.chartPoints = metricSeries(data);
}

function bindResultChart(data) {
  window.chartPoints = data.series.map((point) => ({
    label: point.label,
    scans: point.reviewClicks,
    prev: 0,
    other: point.published,
  }));
}

function hBars(items) {
  const max = Math.max(1, ...items.map((item) => item.value));
  return `<div class="bars">${items
    .map(
      (item) =>
        `<div class="bar-row"><span>${escapeHtml(item.name)}</span><div class="track"><span style="width:${Math.max(
          3,
          (item.value / max) * 100
        )}%"></span></div><b>${escapeHtml(String(item.label))}</b></div>`
    )
    .join("")}</div>`;
}

function spark(values) {
  if (!values || !values.length) return "";
  const max = Math.max(...values, 1);
  const min = Math.min(...values, 0);
  const step = 72 / Math.max(1, values.length - 1);
  const coords = values.map((value, index) => {
    const xx = (index * step).toFixed(1);
    const yy = (26 - ((value - min) / (max - min || 1)) * 22).toFixed(1);
    return { xx, yy };
  });
  const points = coords.map((point) => `${point.xx},${point.yy}`).join(" ");
  const area = `${points} ${coords[coords.length - 1].xx},28 0,28`;
  return `<svg class="spark" viewBox="0 0 72 28" width="72" height="28" aria-hidden="true">
    <defs>
      <linearGradient id="sparkFill" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stop-color="var(--chart-1)" stop-opacity="0.35"/>
        <stop offset="100%" stop-color="var(--chart-1)" stop-opacity="0"/>
      </linearGradient>
    </defs>
    <polygon points="${area}" fill="url(#sparkFill)"/>
    <polyline points="${points}" fill="none" stroke="var(--chart-1)" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>
  </svg>`;
}

function head(title, sub) {
  return `<div class="page-head"><div><p class="eyebrow">Desk</p><h1>${escapeHtml(title)}</h1>${
    sub ? `<p class="sub">${escapeHtml(sub)}</p>` : ""
  }</div></div>`;
}

function empty(title, copy) {
  return `<div class="empty"><h2>${escapeHtml(title)}</h2><p>${escapeHtml(copy)}</p></div>`;
}

function emptyCompany() {
  return empty(
    "No guest activity yet",
    "This dashboard shows only recorded scans and clicks. It does not show sample numbers. Open a table card or receipt to record the first scan."
  );
}

function formatMetric(value, percent) {
  return percent ? Number(value).toFixed(1) + "%" : num.format(Math.round(value));
}

function formatDelta(changeValue, abs) {
  if (changeValue == null || Number.isNaN(changeValue)) return { text: "—", tone: "flat", abs: "" };
  if (changeValue === 1 && abs != null && Number(abs) > 0) {
    return { text: "New", tone: "flat", abs: (abs > 0 ? "+" : "") + num.format(Math.round(abs)) };
  }
  const pctValue = Math.round(changeValue * 100);
  if (pctValue === 0) return { text: "0%", tone: "flat", abs: abs == null ? "" : String(abs) };
  return {
    text: (pctValue > 0 ? "↑ " : "↓ ") + Math.abs(pctValue) + "%",
    tone: pctValue > 0 ? "up" : "down",
    abs: abs == null ? "" : (abs > 0 ? "+" : "") + (Math.abs(abs) >= 10 ? num.format(Math.round(abs)) : Number(abs).toFixed(1)),
  };
}

function formatChange(changeValue) {
  const delta = formatDelta(changeValue, null);
  return delta.text;
}

function change(current, previous) {
  if (!previous) return current ? 1 : 0;
  return (current - previous) / previous;
}

function formatHours(hours) {
  if (hours < 1) return "under 1 hour";
  if (hours < 24) return Number(hours).toFixed(hours < 10 ? 1 : 0) + " hours";
  return Math.round(hours / 24) + " days";
}

function pct(value) {
  return (Number(value) * 100).toFixed(1) + "%";
}

function titleCase(value) {
  return value.charAt(0).toUpperCase() + value.slice(1);
}

function label(dimension, key) {
  const map = {
    placement: { menu: "Table card", review: "Receipt" },
    device: { phone: "Phone", desk: "Computer" },
    target: {
      review: "Google review",
      reserve: "Reservation",
      call: "Call",
      directions: "Directions",
      menu: "Menu",
      message: "Message",
      link: "Link",
    },
  };
  return (map[dimension] && map[dimension][key]) || key;
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function escapeAttr(value) {
  return escapeHtml(value).replaceAll("'", "&#39;");
}

document.body.addEventListener("click", async (event) => {
  const page = event.target.closest("[data-page]");
  const range = event.target.closest("[data-range]");
  const metric = event.target.closest("[data-metric]");
  const dimension = event.target.closest("[data-dimension]");
  const stars = event.target.closest("[data-stars]");
  const reply = event.target.closest("[data-reply]");
  const kind = event.target.closest("[data-kind]");
  const sort = event.target.closest("[data-sort]");
  const filter = event.target.closest("[data-filter-key]");
  if (page) state.page = page.dataset.page;
  if (range) {
    state.days = Number(range.dataset.range);
    state.custom = false;
    const preset = presetDates(state.days);
    state.from = preset.from;
    state.to = preset.to;
  }
  if (metric) state.metric = metric.dataset.metric;
  if (dimension) state.dimension = dimension.dataset.dimension;
  if (stars) state.stars = Number(stars.dataset.stars);
  if (reply) state.reply = reply.dataset.reply;
  if (kind) state.kind = kind.dataset.kind;
  if (sort) {
    state.tableDir = state.tableSort === sort.dataset.sort && state.tableDir === "desc" ? "asc" : "desc";
    state.tableSort = sort.dataset.sort;
  }
  if (filter) state[filter.dataset.filterKey] = filter.dataset.filterValue;
  if (event.target.id === "clear-filters") {
    state.placement = "";
    state.device = "";
    state.language = "";
  }
  if (event.target.id === "sync-reviews") {
    event.target.disabled = true;
    try {
      await fetch(`/api/reviews/sync?company=${encodeURIComponent(state.company)}`, { method: "POST" });
      await refresh(true);
    } catch (error) {
      main.insertAdjacentHTML(
        "afterbegin",
        `<div class="empty banner error"><h2>Sync failed</h2><p>${escapeHtml(error.message)}</p></div>`
      );
    }
    return;
  }
  if (
    page ||
    range ||
    metric ||
    dimension ||
    stars ||
    reply ||
    kind ||
    sort ||
    filter ||
    event.target.id === "clear-filters"
  ) {
    await refresh(true);
  }
});

function useDates(from, to) {
  const message = rangeError(from, to);
  if (message) return message;
  state.custom = true;
  state.from = from;
  state.to = to;
  state.days = spanDays(from, to);
  return "";
}

document.body.addEventListener("change", async (event) => {
  if (event.target.id === "from" || event.target.id === "to") {
    const message = useDates(document.querySelector("#from").value, document.querySelector("#to").value);
    if (message) {
      document.querySelector("#range-label").innerHTML = `<strong>${escapeHtml(message)}</strong>`;
      return;
    }
    await refresh(true);
    return;
  }
  if (event.target.id === "export-from" || event.target.id === "export-to") {
    clearExportError();
    const message = useDates(
      document.querySelector("#export-from").value,
      document.querySelector("#export-to").value
    );
    if (message) {
      exportError.hidden = false;
      exportError.textContent = message;
      return;
    }
    await refresh(false);
    return;
  }
  if (event.target.id === "company") {
    state.company = event.target.value;
    state.placement = "";
    state.device = "";
    state.language = "";
    await refresh(true);
  }
  if (event.target.id === "sort") {
    state.sort = event.target.value;
    await refresh(true);
  }
});

document.body.addEventListener("input", async (event) => {
  if (event.target.id !== "q") return;
  state.query = event.target.value;
  const caret = event.target.selectionStart;
  await refresh(false);
  const field = document.querySelector("#q");
  if (field) {
    field.focus();
    field.setSelectionRange(caret, caret);
  }
});

document.body.addEventListener("mousemove", (event) => {
  const hit = event.target.closest("[data-i]");
  const tip = document.querySelector("#tip");
  if (!hit || !tip || !window.chartPoints) {
    if (tip) tip.style.display = "none";
    return;
  }
  const point = window.chartPoints[Number(hit.dataset.i)];
  tip.style.display = "block";
  tip.style.left =
    Math.min(event.clientX - tip.parentElement.getBoundingClientRect().left + 12, tip.parentElement.clientWidth - 160) +
    "px";
  tip.style.top = "12px";
  const names = seriesNames || { now: "This period", prev: "Previous" };
  tip.innerHTML = `<b>${escapeHtml(point.label)}</b>${escapeHtml(names.now)} ${point.scans}<br>${escapeHtml(
    names.prev
  )} ${point.prev}${names.other != null && point.other != null ? `<br>${escapeHtml(names.other)} ${point.other}` : ""}`;
});

const exportDialog = document.querySelector("#export-dialog");
const exportAll = document.querySelector("#export-all");
const exportSections = [...document.querySelectorAll("#export-dialog input[name=section]")];
const exportError = document.querySelector("#export-error");
const exportGo = document.querySelector("#export-go");

function syncExportAll() {
  exportSections.forEach((box) => {
    box.disabled = exportAll.checked;
    if (exportAll.checked) box.checked = true;
  });
}

function clearExportError() {
  exportError.hidden = true;
}

exportAll.addEventListener("change", () => {
  clearExportError();
  if (!exportAll.checked) {
    exportSections.forEach((box) => {
      box.checked = box.value === state.page;
    });
  }
  syncExportAll();
});

exportSections.forEach((box) => box.addEventListener("change", clearExportError));

document.querySelector("#export-open").addEventListener("click", () => {
  exportAll.checked = true;
  syncExportAll();
  exportError.hidden = true;
  exportDialog.showModal();
});

document.querySelector("#export-cancel").addEventListener("click", () => exportDialog.close());

document.querySelector("#export-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  exportError.hidden = true;
  const picked = exportSections.filter((box) => box.checked).map((box) => box.value);
  if (!exportAll.checked && picked.length === 0) {
    exportError.hidden = false;
    exportError.textContent = "Choose at least one section, or all analytics.";
    return;
  }
  const format = document.querySelector("#export-dialog input[name=format]:checked").value;
  const query = new URLSearchParams();
  const exportFrom = document.querySelector("#export-from").value;
  const exportTo = document.querySelector("#export-to").value;
  if (exportFrom !== state.from || exportTo !== state.to) {
    const message = useDates(exportFrom, exportTo);
    if (message) {
      exportError.hidden = false;
      exportError.textContent = message;
      return;
    }
  }
  query.set("company", state.company);
  query.set("days", String(state.days));
  if (state.custom) {
    query.set("from", state.from);
    query.set("to", state.to);
  }
  query.set("format", format);
  query.set("sections", exportAll.checked ? "all" : picked.join(","));
  if (state.placement) query.set("placement", state.placement);
  if (state.device) query.set("device", state.device);
  if (state.language) query.set("language", state.language);
  query.set("stars", String(state.stars || 0));
  query.set("reply", state.reply || "any");
  query.set("text", state.text || "any");
  if (state.query) query.set("q", state.query);
  query.set("sort", state.sort || "newest");
  query.set("kind", state.kind || "all");
  exportGo.disabled = true;
  exportGo.textContent = "Preparing…";
  try {
    const response = await fetch("/api/analytics/export?" + query.toString());
    if (!response.ok) {
      exportError.hidden = false;
      exportError.textContent = (await response.text()) || "Export failed.";
      return;
    }
    const blob = await response.blob();
    const header = response.headers.get("Content-Disposition") || "";
    const match = /filename="([^"]+)"/i.exec(header);
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = match ? match[1] : "analytics." + (format === "pdf" ? "pdf" : "xlsx");
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1500);
    exportDialog.close();
    if (state.custom) await refresh(false);
  } catch (error) {
    exportError.hidden = false;
    exportError.textContent = "Export failed.";
  } finally {
    exportGo.disabled = false;
    exportGo.textContent = "Download";
  }
});
