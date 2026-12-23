/* QR-79: device-local favorites. Nothing is stored until the guest opts in. */
(function (root) {
  const KEY = "qr-favorites";
  const TTL_MS = 14 * 24 * 60 * 60 * 1000;

  function read() {
    try {
      const raw = localStorage.getItem(KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (!parsed || parsed.optIn !== true || !parsed.expiresAt || parsed.expiresAt < Date.now()) {
        localStorage.removeItem(KEY);
        return null;
      }
      return parsed;
    } catch (error) {
      return null;
    }
  }

  function write(state) {
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
    } catch (error) {
      /* The menu stays usable without storage. */
    }
  }

  function optIn(brandId) {
    write({ optIn: true, brandId: brandId, items: [], expiresAt: Date.now() + TTL_MS });
  }

  function clear() {
    try {
      localStorage.removeItem(KEY);
    } catch (error) {
      /* Ignore a blocked store. */
    }
  }

  function toggle(brandId, itemId) {
    const state = read();
    if (!state || state.brandId !== brandId || !itemId) return read();
    const items = state.items.includes(itemId)
      ? state.items.filter((id) => id !== itemId)
      : state.items.concat(itemId);
    write({ optIn: true, brandId: brandId, items: items, expiresAt: state.expiresAt });
    return read();
  }

  root.KarteFavorites = { read, optIn, clear, toggle, KEY };
})(window);
