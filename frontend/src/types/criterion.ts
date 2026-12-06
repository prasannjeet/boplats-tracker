export type CriterionGroup = 'apartment' | 'building' | 'area';

// One filterable feature from /api/criteria, e.g. { key: 'balcony', label: 'Balcony', group: 'apartment' }.
export interface Criterion {
  key: string;
  label: string;
  group: CriterionGroup;
}
