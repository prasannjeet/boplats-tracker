import { computed } from 'vue';
import { useRoute, useRouter, type LocationQueryRaw } from 'vue-router';
import type { House } from '@/types/house';
import { competitionTier, costPerM2, floorKey, hasFloorplan, imageCount } from '@/lib/derived';
import { daysUntil } from '@/lib/format';

export type ViewMode = 'gallery' | 'list' | 'grid' | 'split';
const VIEW_MODES: readonly ViewMode[] = ['gallery', 'list', 'grid', 'split'];
// Thumbnail size in the gallery view.
export type GallerySize = 's' | 'm' | 'l';
const GALLERY_SIZES: readonly GallerySize[] = ['s', 'm', 'l'];
export type QuickPreset = 'all' | 'spacious' | 'lowqueue' | 'deadline' | 'floorplan';
export type SortKey =
  | 'newest'
  | 'deadline'
  | 'rentLow'
  | 'rentHigh'
  | 'areaLarge'
  | 'areaSmall'
  | 'cppLow'
  | 'queueLow'
  | 'queueHigh'
  | 'roomsMany';
export type DeadlinePreset = 'all' | 'today' | 'next3' | 'next7' | 'month';

export interface Filters {
  q: string;
  cities: string[];
  rooms: number[];
  floors: string[];
  // Criterion keys (/api/criteria); a listing must have every one.
  criteria: string[];
  areaMin: number | null;
  areaMax: number | null;
  rentMin: number | null;
  rentMax: number | null;
  queueMin: number | null;
  queueMax: number | null;
  includeUnknownQueue: boolean;
  deadline: DeadlinePreset;
  hasFloorplan: boolean;
  minImages: number | null;
  hasDescription: boolean;
  view: ViewMode;
  size: GallerySize;
  sort: SortKey;
  preset: QuickPreset;
  types: string[];
}

export const defaultFilters: Filters = {
  q: '',
  cities: [],
  rooms: [],
  floors: [],
  criteria: [],
  areaMin: null,
  areaMax: null,
  rentMin: null,
  rentMax: null,
  queueMin: null,
  queueMax: null,
  includeUnknownQueue: true,
  deadline: 'all',
  hasFloorplan: false,
  minImages: null,
  hasDescription: false,
  view: 'gallery',
  size: 'm',
  sort: 'deadline',
  preset: 'all',
  types: ['residential'],
};

function getString(v: unknown, fallback: string): string {
  if (typeof v === 'string') return v;
  if (Array.isArray(v) && typeof v[0] === 'string') return v[0];
  return fallback;
}

function getNum(v: unknown): number | null {
  const s = getString(v, '');
  if (!s) return null;
  const n = Number(s);
  return Number.isFinite(n) ? n : null;
}

function getBool(v: unknown, fallback: boolean): boolean {
  const s = getString(v, '');
  if (s === '') return fallback;
  return s === '1' || s === 'true';
}

function getList(v: unknown): string[] {
  const s = getString(v, '');
  if (!s) return [];
  return s.split(',').map((p) => p.trim()).filter(Boolean);
}

function oneOf<T extends string>(v: unknown, allowed: readonly T[], fallback: T): T {
  const s = getString(v, fallback);
  return (allowed as readonly string[]).includes(s) ? (s as T) : fallback;
}

function parseFilters(query: Record<string, unknown>): Filters {
  return {
    q: getString(query.q, ''),
    cities: getList(query.cities),
    rooms: getList(query.rooms).map(Number).filter(Number.isFinite),
    floors: getList(query.floors),
    criteria: getList(query.crit),
    areaMin: getNum(query.areaMin),
    areaMax: getNum(query.areaMax),
    rentMin: getNum(query.rentMin),
    rentMax: getNum(query.rentMax),
    queueMin: getNum(query.queueMin),
    queueMax: getNum(query.queueMax),
    includeUnknownQueue: getBool(query.includeUnknownQueue, defaultFilters.includeUnknownQueue),
    deadline: (getString(query.deadline, defaultFilters.deadline) as DeadlinePreset) ?? defaultFilters.deadline,
    hasFloorplan: getBool(query.hasFloorplan, defaultFilters.hasFloorplan),
    minImages: getNum(query.minImages),
    hasDescription: getBool(query.hasDescription, defaultFilters.hasDescription),
    view: oneOf(query.view, VIEW_MODES, defaultFilters.view),
    size: oneOf(query.size, GALLERY_SIZES, defaultFilters.size),
    sort: (getString(query.sort, defaultFilters.sort) as SortKey) ?? defaultFilters.sort,
    preset: (getString(query.preset, defaultFilters.preset) as QuickPreset) ?? defaultFilters.preset,
    types: query.types !== undefined ? getList(query.types) : defaultFilters.types,
  };
}

function serializeFilters(f: Filters): LocationQueryRaw {
  const out: Record<string, string> = {};
  if (f.q) out.q = f.q;
  if (f.cities.length) out.cities = f.cities.join(',');
  if (f.rooms.length) out.rooms = f.rooms.join(',');
  if (f.floors.length) out.floors = f.floors.join(',');
  if (f.criteria.length) out.crit = f.criteria.join(',');
  if (f.areaMin != null) out.areaMin = String(f.areaMin);
  if (f.areaMax != null) out.areaMax = String(f.areaMax);
  if (f.rentMin != null) out.rentMin = String(f.rentMin);
  if (f.rentMax != null) out.rentMax = String(f.rentMax);
  if (f.queueMin != null) out.queueMin = String(f.queueMin);
  if (f.queueMax != null) out.queueMax = String(f.queueMax);
  if (f.includeUnknownQueue !== defaultFilters.includeUnknownQueue) out.includeUnknownQueue = f.includeUnknownQueue ? '1' : '0';
  if (f.deadline !== defaultFilters.deadline) out.deadline = f.deadline;
  if (f.hasFloorplan) out.hasFloorplan = '1';
  if (f.minImages != null) out.minImages = String(f.minImages);
  if (f.hasDescription) out.hasDescription = '1';
  if (f.view !== defaultFilters.view) out.view = f.view;
  if (f.size !== defaultFilters.size) out.size = f.size;
  if (f.sort !== defaultFilters.sort) out.sort = f.sort;
  if (f.preset !== defaultFilters.preset) out.preset = f.preset;
  const isDefaultTypes = f.types.length === 1 && f.types[0] === 'residential';
  if (!isDefaultTypes) out.types = f.types.join(',');
  return out;
}

function deadlineWindowDays(preset: DeadlinePreset): number | null {
  switch (preset) {
    case 'today':
      return 0;
    case 'next3':
      return 3;
    case 'next7':
      return 7;
    case 'month':
      return 30;
    default:
      return null;
  }
}

function applyQuickPreset(f: Filters, h: House, now: number): boolean {
  switch (f.preset) {
    case 'spacious':
      return (h.area ?? 0) >= 65;
    case 'lowqueue':
      return competitionTier(h.queuePoints) === 'low' || (h.queuePoints == null && f.includeUnknownQueue);
    case 'deadline':
      if (!h.applicationDeadline) return false;
      const days = daysUntil(h.applicationDeadline, new Date(now));
      if (days == null) return false;
      return days <= 7;
    case 'floorplan':
      return hasFloorplan(h);
    default:
      return true;
  }
}

function matchesText(h: House, q: string): boolean {
  if (!q) return true;
  const needle = q.toLocaleLowerCase('sv-SE');
  const haystacks: Array<string | null | undefined> = [
    h.displayName,
    h.address,
    h.completeAddress,
    h.street,
    h.city,
    h.areaName,
    h.localId,
    h.number,
    h.description,
    h.descriptionEn,
  ];
  for (const v of haystacks) {
    if (v && v.toLocaleLowerCase('sv-SE').includes(needle)) return true;
  }
  return false;
}

function cityKey(value: string | null | undefined): string {
  if (!value) return '';
  return value.charAt(0).toLocaleUpperCase('sv-SE') + value.slice(1).toLocaleLowerCase('sv-SE');
}

export function filterHouses(houses: House[], f: Filters, now = Date.now()): House[] {
  const deadlineDays = deadlineWindowDays(f.deadline);
  return houses.filter((h) => {
    if (f.types.length && !f.types.includes(h.type ?? '')) return false;
    if (!matchesText(h, f.q)) return false;
    if (f.cities.length && !f.cities.includes(cityKey(h.city))) return false;
    if (f.rooms.length && (h.rooms == null || !f.rooms.includes(h.rooms))) return false;
    if (f.floors.length && !f.floors.includes(floorKey(h) ?? '')) return false;
    if (f.criteria.length) {
      const has = h.criteria ?? [];
      if (!f.criteria.every((c) => has.includes(c))) return false;
    }
    if (f.areaMin != null && (h.area == null || h.area < f.areaMin)) return false;
    if (f.areaMax != null && (h.area == null || h.area > f.areaMax)) return false;
    if (f.rentMin != null && (h.rent == null || h.rent < f.rentMin)) return false;
    if (f.rentMax != null && (h.rent == null || h.rent > f.rentMax)) return false;
    if (h.queuePoints == null) {
      if (!f.includeUnknownQueue) return false;
    } else {
      if (f.queueMin != null && h.queuePoints < f.queueMin) return false;
      if (f.queueMax != null && h.queuePoints > f.queueMax) return false;
    }
    if (deadlineDays != null && h.applicationDeadline) {
      const days = daysUntil(h.applicationDeadline, new Date(now));
      if (days == null) return false;
      // A passed deadline still counts: the ad is open while Vidingehem lists it.
      if (days > deadlineDays) return false;
    } else if (deadlineDays != null && !h.applicationDeadline) {
      return false;
    }
    if (f.hasFloorplan && !hasFloorplan(h)) return false;
    if (f.minImages != null && imageCount(h) < f.minImages) return false;
    if (f.hasDescription && !(h.description && h.description.trim().length > 0)) return false;
    if (!applyQuickPreset(f, h, now)) return false;
    return true;
  });
}

export function sortHouses(houses: House[], sort: SortKey, now = Date.now()): House[] {
  const arr = houses.slice();
  switch (sort) {
    case 'deadline':
      arr.sort((a, b) => deadlineMs(a, now) - deadlineMs(b, now));
      break;
    case 'newest':
      arr.sort((a, b) => fetchedMs(b) - fetchedMs(a));
      break;
    case 'rentLow':
      arr.sort((a, b) => (a.rent ?? Infinity) - (b.rent ?? Infinity));
      break;
    case 'rentHigh':
      arr.sort((a, b) => (b.rent ?? -Infinity) - (a.rent ?? -Infinity));
      break;
    case 'areaLarge':
      arr.sort((a, b) => (b.area ?? -Infinity) - (a.area ?? -Infinity));
      break;
    case 'areaSmall':
      arr.sort((a, b) => (a.area ?? Infinity) - (b.area ?? Infinity));
      break;
    case 'cppLow':
      arr.sort((a, b) => (costPerM2(a) ?? Infinity) - (costPerM2(b) ?? Infinity));
      break;
    case 'queueLow':
      arr.sort((a, b) => (a.queuePoints ?? Infinity) - (b.queuePoints ?? Infinity));
      break;
    case 'queueHigh':
      arr.sort((a, b) => (b.queuePoints ?? -Infinity) - (a.queuePoints ?? -Infinity));
      break;
    case 'roomsMany':
      arr.sort((a, b) => (b.rooms ?? -Infinity) - (a.rooms ?? -Infinity));
      break;
  }
  return arr;
}

// Upcoming deadlines first, soonest first; then passed ones (still listed, so
// about to be renewed), then listings without a deadline.
function deadlineMs(h: House, now: number): number {
  if (!h.applicationDeadline) return now + 3 * 365 * 86400000;
  const t = new Date(h.applicationDeadline).getTime();
  return t >= startOfDay(now) ? t : now + 365 * 86400000 + t / 1e6;
}

function startOfDay(now: number): number {
  const d = new Date(now);
  return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
}

function fetchedMs(h: House): number {
  return h.lastDetailFetchedAt ? new Date(h.lastDetailFetchedAt).getTime() : 0;
}

export function useFilters() {
  const route = useRoute();
  const router = useRouter();

  const filters = computed<Filters>(() => parseFilters(route.query as Record<string, unknown>));

  function update(patch: Partial<Filters>) {
    const next: Filters = { ...filters.value, ...patch };
    router.replace({ path: route.path, query: serializeFilters(next), hash: route.hash });
  }

  // Clears every filter but keeps how the results are shown (view and size).
  function reset() {
    const { view, size } = filters.value;
    router.replace({ path: route.path, query: serializeFilters({ ...defaultFilters, view, size }), hash: route.hash });
  }

  function toggleArray<K extends 'cities' | 'rooms' | 'floors' | 'criteria'>(key: K, value: Filters[K] extends Array<infer V> ? V : never) {
    const current = filters.value[key] as Array<typeof value>;
    const next = current.includes(value) ? current.filter((v) => v !== value) : [...current, value];
    update({ [key]: next } as Partial<Filters>);
  }

  const activeCount = computed(() => {
    const f = filters.value;
    let n = 0;
    if (f.q) n++;
    if (f.cities.length) n++;
    if (f.rooms.length) n++;
    if (f.floors.length) n++;
    if (f.criteria.length) n++;
    if (f.areaMin != null || f.areaMax != null) n++;
    if (f.rentMin != null || f.rentMax != null) n++;
    if (f.queueMin != null || f.queueMax != null) n++;
    if (!f.includeUnknownQueue) n++;
    if (f.deadline !== defaultFilters.deadline) n++;
    if (f.hasFloorplan) n++;
    if (f.minImages != null) n++;
    if (f.hasDescription) n++;
    if (f.preset !== 'all') n++;
    const isDefaultTypes = f.types.length === 1 && f.types[0] === 'residential';
    if (!isDefaultTypes) n++;
    return n;
  });

  return { filters, update, reset, toggleArray, activeCount };
}
