window.BRAND = {
  id: "passport-menu",
  layout: "dining",
  name: "Passport Menu",
  address: "Marktplatz 1",
  market: "DE",
  ui: { lang: "de", menuTitle: "Speisekarte" },
  profile: {
    index: false,
    schemaType: "CafeOrCoffeeShop",
    address: { streetAddress: "Marktplatz 1", addressCountry: "DE" },
  },
  menuGroups: [
    {
      id: "kueche",
      title: "Küche",
      items: [
        {
          id: "suppe",
          name: "Tagessuppe",
          price: "7,50 €",
          passport: {
            translations: { en: { name: "", approved: false } },
            allergens: { gluten: "unknown", milk: "absent", nuts: "contains" },
            diet: { vegan: "unknown" },
          },
        },
      ],
    },
  ],
  locales: { en: { name: "Passport Menu" } },
};
