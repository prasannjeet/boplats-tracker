import { computed, ref } from 'vue';
import { fetchCriteria } from '@/services/criteria';
import type { House } from '@/types/house';
import type { Criterion, CriterionGroup } from '@/types/criterion';

// Shared list from /api/criteria, fetched once per page load. While it is
// empty (loading, failed, or an older backend without the endpoint) every
// criteria UI hides itself. A failure is not cached: the next caller retries.
const criteria = ref<Criterion[]>([]);
let pending: Promise<void> | null = null;

function load(): Promise<void> {
  pending ??= fetchCriteria()
    .then((list) => {
      criteria.value = list;
    })
    .catch(() => {
      pending = null;
    });
  return pending;
}

export const GROUP_TITLES: Record<CriterionGroup, string> = {
  apartment: 'In the apartment',
  building: 'The building',
  area: 'The area',
};

const byKey = computed(() => new Map(criteria.value.map((c) => [c.key, c])));

// A listing's known criteria in display order. Null, absent and [] all mean none.
export function houseCriteria(house: Pick<House, 'criteria'>): Criterion[] {
  const keys = new Set(house.criteria ?? []);
  if (keys.size === 0) return [];
  return criteria.value.filter((c) => keys.has(c.key));
}

// Criteria split into their three groups, empty groups dropped.
export function groupCriteria<T extends Criterion>(list: T[]): Array<{ group: CriterionGroup; title: string; items: T[] }> {
  return (Object.keys(GROUP_TITLES) as CriterionGroup[])
    .map((group) => ({ group, title: GROUP_TITLES[group], items: list.filter((c) => c.group === group) }))
    .filter((g) => g.items.length > 0);
}

export function useCriteria() {
  void load();
  return {
    criteria,
    byKey,
    available: computed(() => criteria.value.length > 0),
  };
}
