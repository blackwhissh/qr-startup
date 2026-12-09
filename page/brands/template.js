// Copy this file to brands/<id>.js and fill it in.
// Open it with ?brand=<id>&entry=menu  (table: menu first)
//              ?brand=<id>&entry=review (bill: review first)
//              ?brand=<id>&lang=en      (English, from locales.en)
// Hours use 24:00 for midnight and 26:00 for 02:00 the next morning.
// days run from 0 (Sunday) to 6 (Saturday).
// Set allowTimePreview true while rehearsing, then false for a real card.
// The review action uses Google's writereview link so the click opens the
// review box. A click is not a completed review. Keep it available to every
// guest. Do not hide it behind a star rating.

window.BRAND = {
  id: "template",
  name: "Neuer Betrieb",
  kicker: "",
  wordmark: "Neuer Betrieb",
  slogan: "",
  place: "Stadt",
  address: "Straße 1, 00000 Stadt",
  directionsUrl: "https://www.google.com/maps/search/?api=1&query=Neuer%20Betrieb",

  // Public page. From the page folder: node build-places.mjs
  // Set index to true only when this page should appear in search.
  profile: {
    index: false,
    schemaType: "FoodEstablishment",
    priceRange: "€€",
    telephone: "+490000000000",
    servesCuisine: [],
    description: "Ein Satz für die Suche, mit Ort und dem, was der Betrieb anbietet.",
    publicAbout: "Ein Satz, den der Gast in zehn Sekunden lesen kann.",
    address: {
      streetAddress: "Straße 1",
      postalCode: "00000",
      addressLocality: "Stadt",
      addressCountry: "DE",
    },
  },

  about: "Ein Satz, den der Gast in zehn Sekunden lesen kann.",

  colors: {
    bg: "#efe6dc",
    paper: "#fffdfb",
    ink: "#1b1412",
    muted: "#6f625c",
    line: "#eadfd4",
    accent: "#ef1c25",
    accentStrong: "#c81018",
  },

  actions: [
    {
      id: "review",
      label: "Google-Bewertung schreiben",
      hint: "Öffnet die Bewertung",
      href: "https://search.google.com/local/writereview?placeid=PLACE_ID",
    },
    {
      id: "message",
      label: "WhatsApp",
      hint: "Nachricht an das Team",
      href: "https://wa.me/490000000000",
    },
    {
      id: "call",
      label: "Anrufen",
      hint: "0000 000000",
      href: "tel:+490000000000",
    },
  ],

  hours: [
    { label: "Mo–Fr", days: [1, 2, 3, 4, 5], open: "09:00", close: "18:00" },
    { label: "Sa", days: [6], open: "10:00", close: "16:00" },
  ],

  notices: [
    {
      title: "Mittagsangebot",
      eyebrow: "Jetzt",
      price: "9,50 €",
      when: "Mo–Fr · 12:00–14:30",
      note: "Ein Satz zum Angebot.",
      days: [1, 2, 3, 4, 5],
      start: "12:00",
      end: "14:30",
    },
  ],

  menus: [
    {
      title: "Speisekarte",
      detail: "PDF oder Fotos",
      href: "https://example.com/menu.pdf",
      pin: true,
    },
  ],

  facts: ["WLAN"],

  links: [{ label: "Instagram", href: "https://instagram.com/" }],

  reviewIntro: {
    title: "Wie war’s?",
    text: "Eine Google-Bewertung hilft anderen Gästen. Sie ist freiwillig.",
  },

  ui: {
    lang: "de",
    open: "Geöffnet",
    closed: "Geschlossen",
    until: "bis",
    opens: "öffnet",
    at: "um",
    today: "heute",
    tomorrow: "morgen",
    now: "Gerade",
    next: "Als Nächstes",
    menus: "Speisekarten",
    moreMenus: "Weitere Karten",
    hours: "Öffnungszeiten",
    about: "Über uns",
    pdf: "PDF",
    tableCard: "Tischkarte",
    billCard: "Mit der Rechnung",
    clockPreview: "Zeitvorschau",
    languageLabel: "Sprache",
    weekdays: ["So", "Mo", "Di", "Mi", "Do", "Fr", "Sa"],
  },

  // Optional. Same indexes as hours, notices and menus. Actions are matched by id.
  // menuLead is the menu index that should open the page in this language.
  locales: {
    en: {
      about: "One sentence a guest can read in ten seconds.",
      menuLead: 0,
      reviewIntro: {
        title: "How was it?",
        text: "A Google review helps other guests. It’s voluntary.",
      },
      actions: {
        review: { label: "Write a Google review", hint: "Opens the review" },
        message: { label: "WhatsApp", hint: "Message the team" },
        call: { label: "Call" },
      },
      hours: [{ label: "Mon–Fri" }, { label: "Sat" }],
      notices: [
        {
          title: "Lunch deal",
          eyebrow: "Now",
          price: "€9.50",
          when: "Mon–Fri · 12:00–14:30",
          note: "One sentence about the offer.",
        },
      ],
      menus: [{ title: "Menu", detail: "PDF or photos" }],
      facts: ["Wi-Fi"],
      ui: {
        open: "Open",
        closed: "Closed",
        until: "until",
        opens: "opens",
        at: "at",
        today: "today",
        tomorrow: "tomorrow",
        now: "Now",
        next: "Next",
        menus: "Menus",
        moreMenus: "More menus",
        hours: "Opening hours",
        about: "About",
        pdf: "PDF",
        tableCard: "Table card",
        billCard: "With the bill",
        clockPreview: "Time preview",
        languageLabel: "Language",
        weekdays: ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"],
      },
    },
  },

  sampleNote: "",
  showEntrySwitch: true,
  allowTimePreview: false,
};
