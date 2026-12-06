import { ref } from 'vue';

// Swedish label (exactly as Vidingehem sends it) → English, from /api/labels.
// Covers type names and descriptions, parking types, floors and features.
// Place names and addresses are not labels and are shown as sent.
const labels = ref<Record<string, string>>({});
let pending: Promise<void> | null = null;

export function loadLabels(): Promise<void> {
  pending ??= fetch('/api/labels')
    .then((res) => {
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return res.json();
    })
    .then((body: Record<string, string>) => {
      labels.value = body;
    })
    .catch(() => {
      pending = null; // not cached: the next caller retries; Swedish shows meanwhile
    });
  return pending;
}

/** The English for a Vidingehem label, or the label itself until one exists. Reactive. */
export function en(label: string): string;
export function en(label: string | null | undefined): string | null;
export function en(label: string | null | undefined): string | null {
  if (label == null) return null;
  return labels.value[label] ?? label;
}
