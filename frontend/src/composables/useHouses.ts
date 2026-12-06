import { ref, computed } from 'vue';
import { fetchHouses } from '@/services/houses';
import type { House } from '@/types/house';

const houses = ref<House[]>([]);
const loading = ref(false);
const loaded = ref(false);
const error = ref<string | null>(null);
const lastLoadedAt = ref<Date | null>(null);

async function load(force = false) {
  if (loading.value) return;
  if (loaded.value && !force) return;
  loading.value = true;
  error.value = null;
  try {
    // The API returns active listings only. Older backends also returned
    // recently ended rows, so drop any that slip through: every view built on
    // this list assumes it is active-only.
    houses.value = (await fetchHouses()).filter((h) => h.endDate == null);
    loaded.value = true;
    lastLoadedAt.value = new Date();
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e);
  } finally {
    loading.value = false;
  }
}

const freshness = computed<Date | null>(() => {
  if (houses.value.length === 0) return lastLoadedAt.value;
  let newest: number | null = null;
  for (const h of houses.value) {
    if (!h.lastDetailFetchedAt) continue;
    const t = new Date(h.lastDetailFetchedAt).getTime();
    if (newest == null || t > newest) newest = t;
  }
  return newest != null ? new Date(newest) : lastLoadedAt.value;
});

// Listing count per city (case-normalised: the data has both "VÄXJÖ" and "Växjö").
const cityCounts = computed<Map<string, number>>(() => {
  const counts = new Map<string, number>();
  for (const h of houses.value) {
    if (!h.city) continue;
    const city = normaliseCity(h.city);
    counts.set(city, (counts.get(city) ?? 0) + 1);
  }
  return counts;
});

const cities = computed<string[]>(() => Array.from(cityCounts.value.keys()).sort());

const citiesByFrequency = computed<string[]>(() =>
  Array.from(cityCounts.value.entries())
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], 'sv-SE'))
    .map(([city]) => city),
);

// Active listings per object type id.
const countByType = computed<Map<string, number>>(() => {
  const counts = new Map<string, number>();
  for (const h of houses.value) {
    if (!h.type) continue;
    counts.set(h.type, (counts.get(h.type) ?? 0) + 1);
  }
  return counts;
});

function normaliseCity(value: string): string {
  return value.charAt(0).toLocaleUpperCase('sv-SE') + value.slice(1).toLocaleLowerCase('sv-SE');
}

export function useHouses() {
  return {
    houses,
    loading,
    loaded,
    error,
    freshness,
    cities,
    citiesByFrequency,
    countByType,
    load,
  };
}
