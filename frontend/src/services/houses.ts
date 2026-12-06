import type { House } from '@/types/house';

// Open listings only: what Momentum currently lists (no end date).
export async function fetchHouses(): Promise<House[]> {
  const res = await fetch('/api/houses');
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}

// One listing, active or ended, with images and floor plans. Null when unknown.
export async function fetchHouse(internalId: number): Promise<House | null> {
  const res = await fetch(`/api/houses/${encodeURIComponent(internalId)}`);
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.json();
}
