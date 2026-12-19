// Shared service-menu selection. Windows are half-open. A later start wins an overlap.
(function (root) {
  function resolveServiceMenu(brand, instant) {
    const schedule = brand && brand.menuSchedule;
    if (!schedule) return (brand && brand.menuGroups) || [];
    const zone = brand.timezone || "UTC";
    const local = localParts(instant || new Date(), zone);
    const special = pickWindow(schedule.specials || [], local, true);
    const service = special || pickWindow(schedule.services || [], local, false);
    const groups = service ? copyGroups(service.groups) : copyGroups(brand.menuGroups || []);
    for (const seasonal of schedule.seasonal || []) {
      if (seasonalActive(seasonal, local.date) && seasonal.group) groups.push(copyGroup(seasonal.group));
    }
    return groups;
  }

  function pickWindow(rows, local, dated) {
    const matches = [];
    rows.forEach((row, index) => {
      if (!row) return;
      if (dated) {
        if (!row.start || !row.end) return;
        const start = stamp(row.start);
        const end = stamp(row.end);
        const now = local.date + "T" + local.time;
        if (now >= start && now < end) matches.push({ row, index, startKey: start });
        return;
      }
      if (inClockWindow(row, local)) matches.push({ row, index, startKey: row.start || "00:00" });
    });
    if (!matches.length) return null;
    matches.sort((a, b) => {
      if (a.startKey === b.startKey) return b.index - a.index;
      return a.startKey < b.startKey ? 1 : -1;
    });
    return matches[0].row;
  }

  function inClockWindow(row, local) {
    const start = minutes(row.start);
    const end = minutes(row.end);
    if (start === end) return false;
    if (end > start) return local.minutes >= start && local.minutes < end;
    return local.minutes >= start || local.minutes < end;
  }

  function seasonalActive(row, date) {
    if (!row || !row.startDate || !row.endDate) return false;
    return date >= row.startDate && date <= row.endDate;
  }

  function localParts(instant, zone) {
    const date = instant instanceof Date ? instant : new Date(instant);
    let parts;
    try {
      parts = new Intl.DateTimeFormat("en-CA", {
        timeZone: zone,
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        hourCycle: "h23",
      }).formatToParts(date);
    } catch (error) {
      parts = new Intl.DateTimeFormat("en-CA", {
        timeZone: "UTC",
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        hourCycle: "h23",
      }).formatToParts(date);
    }
    const map = {};
    parts.forEach((part) => {
      map[part.type] = part.value;
    });
    const hour = map.hour === "24" ? "00" : map.hour;
    return {
      date: map.year + "-" + map.month + "-" + map.day,
      time: hour + ":" + map.minute,
      minutes: Number(hour) * 60 + Number(map.minute),
    };
  }

  function minutes(value) {
    const bits = String(value || "00:00").split(":");
    return Number(bits[0]) * 60 + Number(bits[1] || 0);
  }

  function stamp(value) {
    return String(value || "").slice(0, 16);
  }

  function copyGroups(groups) {
    return (groups || []).map(copyGroup);
  }

  function copyGroup(group) {
    return {
      id: group.id,
      title: group.title,
      note: group.note,
      items: (group.items || []).map((item) => Object.assign({}, item)),
    };
  }

  root.resolveServiceMenu = resolveServiceMenu;
})(typeof window !== "undefined" ? window : globalThis);
