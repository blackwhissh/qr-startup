// General café / restaurant sample. Copy this file to brands/<id>.js for the next place.
// Table card:  ?brand=cafe&entry=menu
// Bill card:   ?brand=cafe&entry=review
// English:     ?brand=cafe&lang=en
// Time preview (this sample only): add &at=10:00 or &at=19:30

window.BRAND = {
  id: "cafe",
  market: "DE",
  layout: "dining",
  name: "Linden",
  wordmark: "Linden",
  place: "Am Markt",
  address: "Marktplatz 1",
  directionsUrl: "https://www.google.com/maps/search/?api=1&query=Marktplatz%201",

  profile: {
    index: false,
    schemaType: "CafeOrCoffeeShop",
    pageColors: { paper: "#faf6ed", ink: "#30251c", muted: "#6c6054", line: "#dbd1c2", accent: "#804127" },
    priceRange: "€€",
    telephone: "+492711234567",
    servesCuisine: ["Café", "Europäisch"],
    description: "Café und Restaurant am Markt. Kaffee am Morgen, eine kurze Küche am Mittag, Wein am Abend.",
    publicAbout: "Ein Café und Restaurant mit einer kurzen Karte. Kaffee am Morgen, Küche am Mittag, Wein am Abend.",
    address: {
      streetAddress: "Marktplatz 1",
      addressCountry: "DE",
    },
  },

  headline: "Ein Tisch für den Mittag und den Abend.",
  lede: "Kaffee am Morgen, eine kurze Küche am Mittag, Wein wenn es dunkel wird.",
  about:
    "Ein Café und Restaurant mit einer kurzen Karte. Für das nächste Lokal tauschen Sie Name, Fotos, Preise und Links in dieser Datei aus.",

  hero: {
    src: "img/linden-room.jpg",
    alt: "Gastraum mit gedeckten Tischen",
  },

  colors: {
    bg: "#c4956a",
    paper: "#141311",
    ink: "#f6f1ea",
    muted: "#b7aea3",
    line: "rgba(246, 241, 234, 0.14)",
    accent: "#f3e4d0",
    accentStrong: "#e7d3b0",
  },

  highlights: [
    {
      src: "img/linden-plate.jpg",
      alt: "Teller mit Brot, Salat und Dip",
      title: "Marktplatte",
      group: "kueche",
    },
    {
      src: "img/linden-fish.jpg",
      alt: "Lachs mit Gurke und Kräutern",
      title: "Lachs",
      group: "kueche",
    },
    {
      src: "img/linden-cake.jpg",
      alt: "Panna cotta mit Erdbeeren",
      title: "Panna cotta",
      group: "suess",
    },
  ],

  actions: [
    {
      id: "reserve",
      label: "Tisch reservieren",
      hint: "Kurzer Anruf",
      href: "tel:+492711234567",
    },
    {
      id: "review",
      label: "Google-Bewertung schreiben",
      hint: "Öffnet die Bewertung",
      href: "https://search.google.com/local/writereview?placeid=ChIJk75D75IcvEcR0smznpznyzU",
    },
    {
      id: "call",
      label: "Anrufen",
      hint: "0271 1234567",
      href: "tel:+492711234567",
    },
  ],

  hours: [
    { label: "Mo–Do", days: [1, 2, 3, 4], open: "08:00", close: "22:00" },
    { label: "Fr & Sa", days: [5, 6], open: "08:00", close: "23:00" },
    { label: "So", days: [0], open: "09:00", close: "22:00" },
  ],

  notices: [
    {
      title: "Frühstück",
      when: "Mo–Sa · 8:00–11:30",
      note: "Kaffee, Ei und Brot.",
      days: [1, 2, 3, 4, 5, 6],
      start: "08:00",
      end: "11:30",
    },
    {
      title: "Frühstück",
      when: "So · 9:00–11:30",
      note: "Kaffee, Ei und Brot.",
      days: [0],
      start: "09:00",
      end: "11:30",
    },
    {
      title: "Mittagstisch",
      when: "11:30–15:00",
      note: "Die kurze Küche, zum Teilen.",
      days: [0, 1, 2, 3, 4, 5, 6],
      start: "11:30",
      end: "15:00",
    },
    {
      title: "Abendkarte",
      when: "Mo–Do & So · 17:30–22:00",
      note: "Küche und ein Glas Wein.",
      days: [0, 1, 2, 3, 4],
      start: "17:30",
      end: "22:00",
    },
    {
      title: "Abendkarte",
      when: "Fr & Sa · 17:30–23:00",
      note: "Küche und ein Glas Wein.",
      days: [5, 6],
      start: "17:30",
      end: "23:00",
    },
  ],

  menuGroups: [
    {
      id: "fruehstueck",
      icon: "cup",
      title: "Frühstück",
      note: "Bis 11:30",
      items: [
        { id: "granola-joghurt", name: "Granola und Joghurt", detail: "Früchte der Saison", price: "6,50 €" },
        { id: "ruehrei-sauerteig", name: "Rührei auf Sauerteig", detail: "Schnittlauch", price: "9,50 €" },
        { id: "broetchen-butter", name: "Brötchen und Butter", detail: "Hauskonfitüre", price: "4,00 €" },
      ],
    },
    {
      id: "kueche",
      icon: "plate",
      title: "Küche",
      note: "Mittag und Abend",
      items: [
        { id: "marktplatte", name: "Marktplatte", detail: "Brot, Salat, Dip", price: "16,00 €" },
        { id: "suppe-woche", name: "Suppe der Woche", detail: "Brot dazu", price: "8,00 €" },
        { id: "ofengemuese", name: "Ofengemüse", detail: "Kräuter, Joghurt", price: "15,00 €" },
        { id: "lachs", name: "Lachs", detail: "Gurke, Kräuter, Spinat", price: "22,00 €" },
      ],
    },
    {
      id: "bar",
      icon: "glass",
      title: "Bar",
      note: "Kaffee und Wein",
      items: [
        { id: "espresso", name: "Espresso", detail: "", price: "2,60 €" },
        { id: "hauswein", name: "Glas Hauswein", detail: "Rot oder weiß", price: "6,00 €" },
        { id: "bier-fass", name: "Bier vom Fass", detail: "0,3 l", price: "4,20 €" },
      ],
    },
    {
      id: "suess",
      icon: "sweet",
      title: "Süßes",
      note: "Zum Kaffee",
      items: [
        { id: "panna-cotta", name: "Panna cotta", detail: "Erdbeeren", price: "6,50 €" },
        { id: "dunkle-schokolade", name: "Dunkle Schokolade", detail: "Meersalz", price: "4,50 €" },
      ],
    },
  ],

  facts: ["WLAN", "Vegetarische Gerichte", "Deutsch und Englisch"],

  links: [{ label: "Instagram", href: "https://instagram.com/" }],

  reviewIntro: {
    title: "Wie war’s?",
    text: "Eine Google-Bewertung hilft den nächsten Gästen. Sie ist freiwillig.",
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
    now: "Jetzt",
    next: "Als Nächstes",
    explore: "Karte ansehen",
    menuTitle: "Die Karte",
    menuLede: "Kurz, saisonal, zum Teilen.",
    hours: "Öffnungszeiten",
    about: "Über uns",
    visit: "Besuch",
    close: "Schließen",
    tableCard: "Tischkarte",
    billCard: "Mit der Rechnung",
    tableInstruction: "Menü auf dem Handy",
    billInstruction: "Bewertung auf dem Handy",
    printCards: "Druckkarten",
    printTitle: "Tisch und Rechnung",
    printHint: "Zwei Blätter. Der Tisch: vier Karten, zweimal schneiden. Die Rechnung: neun Karten für die Tasche, zweimal je Richtung schneiden. 100 %, keine Ränder, Hintergrundgrafiken an.",
    tablePaper: "Tisch",
    billPaper: "Rechnung",
    printAction: "Drucken",
    printBack: "Zur Seite",
    activity: "Aktivität",
    clockPreview: "Zeitvorschau",
    languageLabel: "Sprache",
    weekdays: ["So", "Mo", "Di", "Mi", "Do", "Fr", "Sa"],
  },

  locales: {
    en: {
      place: "On the square",
      address: "Marktplatz 1",
      headline: "A table for lunch, and for the evening.",
      lede: "Morning coffee, lunch on the square and wine after dark.",
      about:
        "A café and restaurant with a short menu. For the next business, swap the name, photos, prices, and links in this file.",
      profile: {
        servesCuisine: ["Café", "European"],
        description: "A café and restaurant on the square. Coffee in the morning, a short kitchen at midday, wine after dark.",
        publicAbout: "A café and restaurant with a short menu. Coffee in the morning, a short kitchen at midday, wine after dark.",
      },
      heroAlt: "Dining room with set tables",
      highlights: [
        { title: "Market plate", alt: "Plate with bread, salad, and dip" },
        { title: "Salmon", alt: "Salmon with cucumber and herbs" },
        { title: "Panna cotta", alt: "Panna cotta with strawberries" },
      ],
      reviewIntro: {
        title: "How was it?",
        text: "A Google review helps the next guest. It is voluntary.",
      },
      actions: {
        reserve: { label: "Book a table", hint: "A short call" },
        review: { label: "Write a Google review", hint: "Opens the review" },
        call: { label: "Call", hint: "0271 1234567" },
      },
      hours: [{ label: "Mon–Thu" }, { label: "Fri & Sat" }, { label: "Sun" }],
      notices: [
        { title: "Breakfast", when: "Mon–Sat · 8:00–11:30", note: "Coffee, eggs, and bread." },
        { title: "Breakfast", when: "Sun · 9:00–11:30", note: "Coffee, eggs, and bread." },
        { title: "Lunch table", when: "11:30–15:00", note: "The short kitchen, made for sharing." },
        { title: "Evening menu", when: "Mon–Thu & Sun · 17:30–22:00", note: "Kitchen, and a glass of wine." },
        { title: "Evening menu", when: "Fri & Sat · 17:30–23:00", note: "Kitchen, and a glass of wine." },
      ],
      menuGroups: [
        {
          id: "fruehstueck",
          title: "Breakfast",
          note: "Until 11:30",
          items: [
            { id: "granola-joghurt", name: "Granola and yogurt", detail: "Seasonal fruit" },
            { id: "ruehrei-sauerteig", name: "Scrambled eggs on sourdough", detail: "Chives" },
            { id: "broetchen-butter", name: "Bread and butter", detail: "House jam" },
          ],
        },
        {
          id: "kueche",
          title: "Kitchen",
          note: "Lunch and evening",
          items: [
            { id: "marktplatte", name: "Market plate", detail: "Bread, salad, dip" },
            { id: "suppe-woche", name: "Soup of the week", detail: "Bread on the side" },
            { id: "ofengemuese", name: "Oven vegetables", detail: "Herbs, yogurt" },
            { id: "lachs", name: "Salmon", detail: "Cucumber, herbs, spinach" },
          ],
        },
        {
          id: "bar",
          title: "Bar",
          note: "Coffee and wine",
          items: [
            { id: "espresso", name: "Espresso", detail: "" },
            { id: "hauswein", name: "Glass of house wine", detail: "Red or white" },
            { id: "bier-fass", name: "Draft beer", detail: "0.3 l" },
          ],
        },
        {
          id: "suess",
          title: "Dessert",
          note: "With coffee",
          items: [
            { id: "panna-cotta", name: "Panna cotta", detail: "Strawberries" },
            { id: "dunkle-schokolade", name: "Dark chocolate", detail: "Sea salt" },
          ],
        },
      ],
      facts: ["Wi-Fi", "Vegetarian dishes", "German and English"],
      links: [{ label: "Instagram" }],
      sampleNote:
        "Sample for a café or restaurant. The name, photos, prices, and links live in one file. Photos: Unsplash. A review is voluntary.",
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
        explore: "Explore the menu",
        menuTitle: "The menu",
        menuLede: "Short, seasonal, made for the table.",
        hours: "Opening hours",
        about: "About",
        visit: "Visit",
        close: "Close",
        tableCard: "Table card",
        billCard: "With the bill",
        tableInstruction: "Menu on your phone",
        billInstruction: "Review on your phone",
        printCards: "Print cards",
        printTitle: "Table and bill",
        printHint: "Two sheets. The table: four cards, cut twice. The bill: nine pocket cards, two cuts each way. 100%, no margins, and turn background graphics on.",
        tablePaper: "Table",
        billPaper: "Bill",
        printAction: "Print",
        printBack: "Back to the page",
        activity: "Activity",
        clockPreview: "Time preview",
        languageLabel: "Language",
        weekdays: ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"],
      },
    },
  },

  sampleNote:
    "Beispiel für ein Café oder Restaurant. Name, Fotos, Preise und Links stehen in einer Datei. Fotos: Unsplash. Eine Bewertung ist freiwillig.",
  showEntrySwitch: true,
  allowTimePreview: true,
};
