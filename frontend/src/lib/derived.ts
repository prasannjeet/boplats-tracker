import { en } from '@/lib/labels';
import type { House } from '@/types/house';
import type { ObjectType } from '@/types/objectType';

export type CompetitionTier = 'low' | 'medium' | 'high' | 'very-high' | 'unknown';

export function competitionTier(queuePoints: number | null | undefined): CompetitionTier {
  if (queuePoints == null) return 'unknown';
  if (queuePoints < 1500) return 'low';
  if (queuePoints < 2800) return 'medium';
  if (queuePoints < 4200) return 'high';
  return 'very-high';
}

export function competitionLabel(tier: CompetitionTier): string {
  switch (tier) {
    case 'low':
      return 'low queue';
    case 'medium':
      return 'medium competition';
    case 'high':
      return 'high competition';
    case 'very-high':
      return 'very high competition';
    default:
      return 'unknown queue';
  }
}

export function costPerM2(house: Pick<House, 'rent' | 'area'>): number | null {
  if (house.rent == null || house.area == null || house.area <= 0) return null;
  return house.rent / house.area;
}

export function locationLabel(house: House): string {
  const parts: string[] = [];
  if (house.city) parts.push(titleish(house.city));
  if (house.areaName && !parts.includes(titleish(house.areaName))) parts.push(titleish(house.areaName));
  if (house.floorDisplayName) parts.push(en(house.floorDisplayName));
  return parts.join(' · ');
}

function titleish(value: string): string {
  if (!value) return value;
  // sv-SE locale; keep Å/Ä/Ö
  return value.charAt(0).toLocaleUpperCase('sv-SE') + value.slice(1).toLocaleLowerCase('sv-SE');
}

export function primaryImage(house: House): string | null {
  if (house.images && house.images.length > 0) return house.images[0].address;
  return house.imageUrl ?? null;
}

export function galleryImages(house: House): string[] {
  const out: string[] = [];
  const seen = new Set<string>();
  for (const img of house.images ?? []) {
    if (img.address && !seen.has(img.address)) {
      seen.add(img.address);
      out.push(img.address);
    }
  }
  if (out.length === 0 && house.imageUrl) out.push(house.imageUrl);
  return out;
}

export function hasFloorplan(house: House): boolean {
  return (house.floorplans?.length ?? 0) > 0;
}

export function imageCount(house: House): number {
  return (house.images?.length ?? 0) || (house.imageUrl ? 1 : 0);
}

export function shortHeadline(house: House): string {
  return house.displayName ?? house.address ?? house.completeAddress ?? `Listing ${house.id}`;
}

export function typeIcon(typeId: string | null | undefined): string {
  switch ((typeId ?? '').toLowerCase()) {
    case 'parking': return 'P';
    case 'student': return 'S';
    case 'trygghetsboende': return 'T';
    case 'residential': return '⌂';
    default: return '⌂';
  }
}

export function typeSvgIcon(typeId: string | null | undefined): string {
  const t = (typeId ?? '').toLowerCase();
  if (t === 'parking') {
    return `<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor" xmlns="http://www.w3.org/2000/svg" aria-hidden="true"><path d="M13 3H6v18h4v-6h3c3.31 0 6-2.69 6-6s-2.69-6-6-6zm.2 8H10V7h3.2c1.1 0 2 .9 2 2s-.9 2-2 2z"/></svg>`;
  }
  return `<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor" xmlns="http://www.w3.org/2000/svg" aria-hidden="true"><path d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>`;
}

export function competitionDisplay(house: Pick<House, 'queuePoints' | 'nrApplications'>): string | null {
  if (house.queuePoints != null) {
    return `${Math.round(house.queuePoints).toLocaleString('sv-SE')} pts`;
  }
  if (house.nrApplications != null) {
    return `${house.nrApplications.toLocaleString('sv-SE')} applicants`;
  }
  return null;
}

// The API sends included features as a JSON array; a string is still accepted.
export function parseAmenities(includedJson: unknown): string[] {
  if (!includedJson) return [];
  try {
    const parsed = typeof includedJson === 'string' ? JSON.parse(includedJson) : includedJson;
    if (!Array.isArray(parsed)) return [];
    return parsed
      .map((item: unknown) => {
        if (typeof item === 'object' && item !== null && 'displayName' in item) {
          const name = (item as { displayName: unknown }).displayName;
          return typeof name === 'string' ? name : '';
        }
        return '';
      })
      .filter(Boolean);
  } catch {
    return [];
  }
}

export function typePriceRange(ot: Pick<ObjectType, 'minPrice' | 'maxPrice'>): string | null {
  const { minPrice, maxPrice } = ot;
  const fmt = (n: number) => Math.round(n).toLocaleString('sv-SE');
  if (minPrice != null && maxPrice != null) {
    if (minPrice === maxPrice) return `${fmt(minPrice)} kr/month`;
    return `${fmt(minPrice)}–${fmt(maxPrice)} kr/month`;
  }
  if (minPrice != null) return `from ${fmt(minPrice)} kr/month`;
  if (maxPrice != null && maxPrice > 0) return `up to ${fmt(maxPrice)} kr/month`;
  return null;
}

export function typeSizeRange(ot: Pick<ObjectType, 'minRooms' | 'maxRooms' | 'minSize' | 'maxSize'>): string | null {
  const { minRooms, maxRooms, minSize, maxSize } = ot;
  const parts: string[] = [];
  if (minRooms != null && maxRooms != null && minRooms !== maxRooms) {
    parts.push(`${minRooms}–${maxRooms} rooms`);
  }
  if (minSize != null && maxSize != null && maxSize > 0 && minSize !== maxSize) {
    parts.push(`${Math.round(minSize)}–${Math.round(maxSize)} m²`);
  }
  return parts.join(' · ') || null;
}

export function formatListingCount(count: number): string {
  return count === 1 ? '1 active listing' : `${count.toLocaleString('sv-SE')} active listings`;
}

// Floor as a short key from Momentum's "Våning N" / "Våning BV" label, for
// filtering and URLs. KV = basement, sut = lower ground, BV = ground floor.
export function floorKey(house: Pick<House, 'floorDisplayName'>): string | null {
  const raw = house.floorDisplayName?.replace(/^våning\s*/i, '').trim().toLowerCase();
  return raw ? raw : null;
}

const FLOOR_ORDER: Record<string, number> = { kv: -2, sut: -1, bv: 0 };

export function floorOrder(key: string): number {
  if (key in FLOOR_ORDER) return FLOOR_ORDER[key];
  const n = Number(key);
  return Number.isFinite(n) ? n : 1000;
}

export interface SliderBounds {
  min: number;
  max: number;
  step: number;
}

// Slider range from the values present, on a round 1/2/5 step that gives
// about 100 stops. Null when there is nothing to choose between.
export function sliderBounds(values: number[]): SliderBounds | null {
  if (values.length === 0) return null;
  const lo = Math.min(...values);
  const hi = Math.max(...values);
  if (hi <= lo) return null;
  const raw = (hi - lo) / 100;
  const mag = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 5, 10].map((m) => m * mag).find((s) => s >= raw) ?? 10 * mag;
  const clean = (n: number) => Number(n.toFixed(10));
  return { min: clean(Math.floor(lo / step) * step), max: clean(Math.ceil(hi / step) * step), step: clean(step) };
}
