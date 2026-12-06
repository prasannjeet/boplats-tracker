import type { Criterion, CriterionGroup } from '@/types/criterion';

const GROUPS: readonly CriterionGroup[] = ['apartment', 'building', 'area'];

// The filterable criteria, in display order. Throws when the backend has no
// such endpoint (older deployments answer 404).
export async function fetchCriteria(): Promise<Criterion[]> {
  const res = await fetch('/api/criteria');
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const body: unknown = await res.json();
  if (!Array.isArray(body)) throw new Error('criteria is not a list');
  return body.filter(
    (c): c is Criterion =>
      typeof c?.key === 'string' && typeof c?.label === 'string' && GROUPS.includes(c?.group),
  );
}
