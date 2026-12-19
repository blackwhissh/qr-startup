// Per-location market settings. Unknown markets do not assume euro or Berlin time.

export const MARKETS = {
  DE: {
    language: "de",
    currency: "EUR",
    addressFormat: "de",
    timezone: "Europe/Berlin",
  },
  GE: {
    language: "ka",
    currency: "GEL",
    addressFormat: "ge",
    timezone: "Asia/Tbilisi",
  },
};

export function resolveMarket(brand) {
  const source = brand || {};
  const address = (source.profile && source.profile.address) || {};
  const code = String(source.market || address.addressCountry || "")
    .trim()
    .toUpperCase();
  const known = MARKETS[code];
  if (known) {
    return {
      code,
      language: source.language || known.language,
      currency: source.currency || known.currency,
      addressFormat: source.addressFormat || known.addressFormat,
      timezone: source.timezone || known.timezone,
      fallback: false,
    };
  }
  return {
    code: "unknown",
    language: source.language || (source.ui && source.ui.lang) || "en",
    currency: source.currency || "",
    addressFormat: source.addressFormat || "unknown",
    timezone: knownTimezone(source.timezone) ? source.timezone : "UTC",
    fallback: true,
  };
}

export function formatMarketAddress(brand, market) {
  const settings = market || resolveMarket(brand);
  const address = (brand && brand.profile && brand.profile.address) || {};
  const street = String(address.streetAddress || (brand && brand.address) || "").trim();
  const postal = String(address.postalCode || "").trim();
  const city = String(address.addressLocality || "").trim();
  if (settings.addressFormat === "de") {
    return [street, [postal, city].filter(Boolean).join(" ")].filter(Boolean).join(", ");
  }
  if (settings.addressFormat === "ge") {
    return [street, city].filter(Boolean).join(", ");
  }
  return String((brand && brand.address) || street).trim();
}

export function localClock(timezone, instant) {
  const zone = knownTimezone(timezone) ? timezone : "UTC";
  const date = instant instanceof Date ? instant : new Date(instant);
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: zone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
    timeZoneName: "shortOffset",
  }).formatToParts(date);
  const map = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  const hour = map.hour === "24" ? "00" : map.hour;
  return {
    timezone: zone,
    date: `${map.year}-${map.month}-${map.day}`,
    time: `${hour}:${map.minute}`,
    offset: map.timeZoneName || "",
  };
}

function knownTimezone(timezone) {
  if (!timezone) return false;
  try {
    new Intl.DateTimeFormat("en-US", { timeZone: timezone }).format(new Date());
    return true;
  } catch {
    return false;
  }
}
