// Line icons for the criteria, drawn on a 24×24 grid as stroke-only paths
// (rendered with stroke: currentColor, like the app's other icons).

// A circle as a path, so every icon is a plain list of `d` strings.
const circle = (cx: number, cy: number, r: number) =>
  `M${cx - r} ${cy}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0`;

const wave = (y: number) => `M2 ${y}c2-2 4-2 6 0s4 2 6 0 4-2 6 0`;

export const CRITERION_ICONS: Record<string, string[]> = {
  // In the apartment
  balcony: ['M8 12V4h8v8', 'M3 12h18', 'M3 20h18', 'M4 12v8', 'M20 12v8', 'M9 12v8', 'M15 12v8'],
  patio_garden: ['M12 21v-8', 'M12 13c0-3-2-5-5-5 0 3 2 5 5 5z', 'M12 15c0-3 2-5 5-5 0 3-2 5-5 5z', 'M5 21h14'],
  glazed_balcony: ['M4 3h16v18H4z', 'M12 3v10', 'M4 13h16', 'M8 13v8', 'M16 13v8', 'M7 9l2-2'],
  dishwasher: ['M5 3h14v18H5z', 'M5 7h14', 'M8 5h.01', 'M11 5h.01', 'M8 17h8', 'M9 11v6', 'M12 11v6', 'M15 11v6'],
  washing_machine: ['M5 3h14v18H5z', 'M5 7h14', 'M8 5h.01', 'M11 5h.01', circle(12, 14, 4), 'M10 14.5c.7-.7 1.3.7 2 0s1.3-.7 2 0'],
  accessible: ['M5 3h14v18H5z', 'M9 10l3-3 3 3', 'M9 14l3 3 3-3'],
  furnished: ['M5 10V8a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v2', 'M3 12a2 2 0 0 1 4 0v2h10v-2a2 2 0 0 1 4 0v5H3z', 'M5 17v2', 'M19 17v2'],
  internet_included: ['M2 9a15 15 0 0 1 20 0', 'M5 12.5a10 10 0 0 1 14 0', 'M8.5 16a5 5 0 0 1 7 0', 'M12 19.5h.01'],
  electricity_included: ['M13 2 4 14h7l-1 8 9-12h-7z'],
  parking: ['M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z', 'M10 17V7h3a3 3 0 0 1 0 6h-3'],

  // The building
  new_build: ['M6 21V3', 'M3 21h7', 'M6 5h14', 'M6 9l4-4', 'M17 5v5', 'M15 10h4v3h-4z'],
  renovated: ['M4 4h12v5H4z', 'M16 6.5h3v5h-8v3', 'M10 14.5h2v6h-2z'],
  open_plan: ['M3 4h18v16H3z', 'M12 4v6', 'M3 14h5', 'M16 20v-4'],
  smoke_free: ['M3 13h11v4H3z', 'M17 13v4', 'M20 13v4', 'M3 3l18 18'],
  courtyard: ['M3 21V9l4-3v15', 'M21 21V9l-4-3v15', 'M12 21v-4', circle(12, 13.5, 3), 'M2 21h20'],
  common_room: [circle(9, 8, 3), 'M3 20v-1a5 5 0 0 1 5-5h2a5 5 0 0 1 5 5v1', circle(17, 9, 2.5), 'M16 14h1a4 4 0 0 1 4 4v1'],

  // The area
  nature: ['M5 19c0-8 6-14 15-14 0 9-6 15-14 15', 'M5 19l8-8', 'M3 21l2-2'],
  lake: [wave(7), wave(12), wave(17)],
  child_friendly: ['M12 4a8 8 0 0 1 8 8h-8z', 'M4 12h16a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4', 'M4 12 2 8', circle(8, 19, 1.5), circle(16, 19, 1.5)],
  central: ['M5 8h14l-1 13H6z', 'M9 8V6a3 3 0 0 1 6 0v2'],
  public_transport: ['M6 3h12a2 2 0 0 1 2 2v12H4V5a2 2 0 0 1 2-2z', 'M4 11h16', 'M7 17v3', 'M17 17v3', 'M8 14h.01', 'M16 14h.01'],
  near_campus: ['M2 9l10-5 10 5-10 5z', 'M6 11v5c0 1.5 3 3 6 3s6-1.5 6-3v-5', 'M22 9v6'],
  sports: [circle(12, 12, 9), 'M3 12h18', 'M12 3c3 3 3 15 0 18', 'M12 3c-3 3-3 15 0 18'],
  view: ['M2 20l7-11 5 7 3-4 5 8z', circle(17, 5, 2)],
};

// Shown for a key this build has no drawing for (a criterion added later).
export const FALLBACK_CRITERION_ICON = ['M5 12l4 4 10-10'];
