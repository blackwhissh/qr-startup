// Cafe Extrablatt Siegen. Copy brands/template.js for the next business.
// Table card:  ?brand=extrablatt&entry=menu
// Bill card:   ?brand=extrablatt&entry=review
// English:     ?brand=extrablatt&lang=en
// Time preview (this sample only): add &at=09:30 or &at=19:00

window.BRAND = {
  id: "extrablatt",
  name: "Cafe Extrablatt",
  kicker: "Cafe",
  wordmark: "extrablatt",
  slogan: "Das gewisse Extra.",
  place: "Siegen",
  address: "Bahnhofstraße 4, 57072 Siegen",

  profile: {
    index: false,
    schemaType: "CafeOrCoffeeShop",
    priceRange: "€€",
    telephone: "+4927170305669",
    servesCuisine: ["Café"],
    description: "Café in der Bahnhofstraße in Siegen. Frühstück, Tageskarte und Bar, mit Kinderecke, WLAN und barrierefreiem Zugang.",
    address: {
      streetAddress: "Bahnhofstraße 4",
      postalCode: "57072",
      addressLocality: "Siegen",
      addressCountry: "DE",
    },
  },
  directionsUrl:
    "https://www.google.com/maps/search/?api=1&query=Cafe%20Extrablatt%20Bahnhofstra%C3%9Fe%204%2C%2057072%20Siegen",

  about:
    "Seit 2013 in der Bahnhofstraße. Frühstück, Tageskarte und Bar, mit Kinderecke, WLAN und barrierefreiem Zugang.",

  colors: {
    bg: "#efe6dc",
    paper: "#fffdfb",
    ink: "#1b1412",
    muted: "#6f625c",
    line: "#eadfd4",
    accent: "#ef1c25",
    accentStrong: "#c81018",
  },

  // A click opens Google's review box. It is not a published review.
  actions: [
    {
      id: "review",
      label: "Google-Bewertung schreiben",
      hint: "Öffnet die Bewertung",
      href: "https://search.google.com/local/writereview?placeid=ChIJk75D75IcvEcR0smznpznyzU",
    },
    {
      id: "reserve",
      label: "Tisch reservieren",
      hint: "Frühstück und Abend",
      href: "https://interna.cafe-extrablatt.de/reservations/make/e4e70c4c-2b9f-403f-8c43-df58011965ae/web",
    },
    {
      id: "call",
      label: "Anrufen",
      hint: "0271 70305669",
      href: "tel:+4927170305669",
    },
  ],

  // days: 0 Sunday … 6 Saturday. close 24:00 is midnight, 26:00 is 02:00 the next day.
  hours: [
    { label: "Mo–Do", days: [1, 2, 3, 4], open: "08:00", close: "24:00" },
    { label: "Fr & Sa", days: [5, 6], open: "08:00", close: "26:00" },
    { label: "So & Feiertage", days: [0], open: "09:00", close: "24:00" },
  ],

  notices: [
    {
      title: "Frühstücksbuffet",
      eyebrow: "Jetzt",
      price: "12,95 €",
      when: "Mo–Sa · 8:30–12:00",
      note: "So & Feiertage 9:00–13:00 · 16,95 €. Kinder bis 4 Jahre frei, bis 10 Jahre die Hälfte.",
      days: [1, 2, 3, 4, 5, 6],
      start: "08:30",
      end: "12:00",
    },
    {
      title: "Frühstücksbuffet",
      eyebrow: "Jetzt",
      price: "16,95 €",
      when: "So & Feiertage · 9:00–13:00",
      note: "Kinder bis 4 Jahre frei, bis 10 Jahre die Hälfte.",
      days: [0],
      start: "09:00",
      end: "13:00",
    },
    {
      title: "Shaker Time",
      eyebrow: "Jetzt",
      price: "6 €",
      when: "Täglich ab 18:00",
      note: "Cocktails 6 €, alkoholfrei 5 €, Jumbo 7 €.",
      days: [0, 1, 2, 3, 4],
      start: "18:00",
      end: "24:00",
    },
    {
      title: "Shaker Time",
      eyebrow: "Jetzt",
      price: "6 €",
      when: "Fr & Sa ab 18:00",
      note: "Cocktails 6 €, alkoholfrei 5 €, Jumbo 7 €.",
      days: [5, 6],
      start: "18:00",
      end: "26:00",
    },
  ],

  menus: [
    {
      title: "Speisekarte",
      detail: "Essen und Snacks",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Speisekarten/Cafe-Extrablatt-Siegen-Speisekarte-Web.pdf",
      pin: true,
    },
    {
      title: "English menu",
      detail: "The same card in English",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Cafe-Extrablatt-Speisekarte-Englisch.pdf",
      pin: true,
    },
    {
      title: "Heißgetränke",
      detail: "Kaffee und Tee",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Heissgetraenkekarte/Cafe-Extrablatt-Heissgetraenkekarte-PE01.pdf",
    },
    {
      title: "Barkarte",
      detail: "Drinks",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Barkarte/Cafe-Extrablatt-Siegen-Barkarte.pdf",
    },
    {
      title: "Mittagsschnäppchen",
      detail: "Mittagsangebot",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Mittag/Cafe-Extrablatt-Siegen-Mittag.pdf",
    },
    {
      title: "Kinderkarte",
      detail: "Für Kinder",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Extrakarten/Cafe-Extrablatt-Kinderkarte-Web.pdf",
    },
    {
      title: "Waffelkarte",
      detail: "Süßes",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Waffelkarten/Cafe-Extrablatt-Waffelkarte-PE01.pdf",
    },
    {
      title: "Herbst- und Winterkarte",
      detail: "Saison",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Saisonkarten/Cafe-Extrablatt-Saisonkarte-Herbst-Winter-PE01.pdf",
    },
    {
      title: "Allergene",
      detail: "Kennzeichnung",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Cafe-Extrablatt-Allergenkennzeichnung.pdf",
    },
    {
      title: "Feiertagszeiten",
      detail: "Sonderöffnungen",
      href: "https://cafe-extrablatt.de/fileadmin/pdf/Feiertagsoeffnungszeiten/Cafe-Extrablatt-Siegen-Feiertagsoeffnungszeiten-Web.pdf",
    },
  ],

  facts: ["WLAN", "Kinderecke", "Barrierefrei", "Wickeltisch", "EC, Mastercard, Visa"],

  links: [
    { label: "Instagram", href: "https://instagram.com/cafe_extrablatt" },
    { label: "Website", href: "https://cafe-extrablatt.de/standorte/details/cafe-extrablatt-siegen" },
    { label: "Facebook", href: "https://www.facebook.com/cafeextrablatt" },
  ],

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

  locales: {
    en: {
      about:
        "On Bahnhofstraße since 2013. Breakfast, the daily menu and a bar, with a play corner, Wi-Fi and step-free access.",
      profile: {
        servesCuisine: ["Café"],
        description:
          "A café on Bahnhofstraße in Siegen. Breakfast, the daily menu and a bar, with a play corner, Wi-Fi and step-free access.",
      },
      menuLead: 1,
      sampleNote:
        "Sample page. The menus open PDFs from cafe-extrablatt.de. This is not the restaurant’s official site.",
      reviewIntro: {
        title: "How was it?",
        text: "A Google review helps other guests. It’s voluntary.",
      },
      actions: {
        review: { label: "Write a Google review", hint: "Opens the review" },
        reserve: { label: "Reserve a table", hint: "Breakfast and evening" },
        call: { label: "Call", hint: "0271 70305669" },
      },
      hours: [{ label: "Mon–Thu" }, { label: "Fri & Sat" }, { label: "Sun & holidays" }],
      notices: [
        {
          title: "Breakfast buffet",
          eyebrow: "Now",
          price: "€12.95",
          when: "Mon–Sat · 8:30–12:00",
          note: "Sun & holidays 9:00–13:00 · €16.95. Children up to 4 eat free, up to 10 pay half.",
        },
        {
          title: "Breakfast buffet",
          eyebrow: "Now",
          price: "€16.95",
          when: "Sun & holidays · 9:00–13:00",
          note: "Children up to 4 eat free, up to 10 pay half.",
        },
        {
          title: "Shaker Time",
          eyebrow: "Now",
          price: "€6",
          when: "Daily from 18:00",
          note: "Cocktails €6, non-alcoholic €5, jumbo €7.",
        },
        {
          title: "Shaker Time",
          eyebrow: "Now",
          price: "€6",
          when: "Fri & Sat from 18:00",
          note: "Cocktails €6, non-alcoholic €5, jumbo €7.",
        },
      ],
      menus: [
        { title: "Food menu", detail: "In German" },
        { title: "English menu", detail: "Full menu" },
        { title: "Hot drinks", detail: "Coffee and tea" },
        { title: "Bar menu", detail: "Drinks" },
        { title: "Lunch deal", detail: "Midday offer" },
        { title: "Kids’ menu", detail: "For children" },
        { title: "Waffle menu", detail: "Something sweet" },
        { title: "Autumn and winter", detail: "Seasonal" },
        { title: "Allergens", detail: "Labelling" },
        { title: "Holiday hours", detail: "Special opening times" },
      ],
      facts: ["Wi-Fi", "Play corner", "Step-free", "Changing table", "EC, Mastercard, Visa"],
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

  sampleNote:
    "Musterseite. Die Karten öffnen die PDFs von cafe-extrablatt.de. Keine offizielle Seite des Hauses.",
  showEntrySwitch: true,
  allowTimePreview: true,
};
