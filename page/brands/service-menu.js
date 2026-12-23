// Schedule fixture. Not the Linden demo. Table card: ?brand=service-menu&entry=menu&at=2026-12-19T12:30

window.BRAND = {
  id: "service-menu",
  layout: "dining",
  name: "Service Menu",
  address: "Marktplatz 1",
  timezone: "Europe/Berlin",
  market: "DE",
  allowTimePreview: true,
  ui: { lang: "de", menuTitle: "Speisekarte" },
  profile: {
    index: false,
    schemaType: "CafeOrCoffeeShop",
    address: { streetAddress: "Marktplatz 1", addressCountry: "DE" },
  },
  menuGroups: [
    {
      id: "all-day",
      title: "Ganztags",
      items: [{ id: "wasser", name: "Wasser", price: "2,00 €" }],
    },
  ],
  menuSchedule: {
    services: [
      {
        id: "breakfast",
        start: "08:00",
        end: "11:00",
        groups: [{ id: "breakfast", title: "Frühstück", items: [{ id: "kraeuter", name: "Kräuterbrot", price: "6,50 €" }] }],
      },
      {
        id: "lunch",
        start: "11:00",
        end: "17:00",
        groups: [{ id: "lunch", title: "Mittag", items: [{ id: "suppe", name: "Tagessuppe", price: "7,50 €" }] }],
      },
      {
        id: "dinner",
        start: "22:00",
        end: "02:00",
        groups: [{ id: "dinner", title: "Nachtkarte", items: [{ id: "brot", name: "Nachtbrot", price: "8,00 €" }] }],
      },
    ],
    specials: [
      {
        id: "soup",
        start: "2026-12-19T12:00",
        end: "2026-12-19T14:00",
        groups: [{ id: "soup", title: "Suppenzeit", items: [{ id: "kuerbis", name: "Kürbissuppe", price: "6,00 €" }] }],
      },
    ],
    seasonal: [
      {
        id: "spargel",
        startDate: "2026-04-01",
        endDate: "2026-06-15",
        group: { id: "spargel", title: "Spargel", items: [{ id: "spargel", name: "Spargel", price: "14,00 €" }] },
      },
    ],
  },
};
