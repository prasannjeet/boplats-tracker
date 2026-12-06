<script setup lang="ts">
import { computed, ref, watch } from 'vue';

// Two native range inputs over one track: a min/max slider with keyboard and
// screen-reader support for free. A handle at its end means "no limit" (null).
const props = defineProps<{
  label: string;
  min: number;
  max: number;
  step: number;
  low: number | null;
  high: number | null;
  format: (n: number) => string;
}>();
const emit = defineEmits<{ (e: 'change', low: number | null, high: number | null): void }>();

const lo = ref(props.min);
const hi = ref(props.max);

function clamp(n: number): number {
  return Math.min(props.max, Math.max(props.min, n));
}

watch(
  () => [props.low, props.high, props.min, props.max],
  () => {
    lo.value = clamp(props.low ?? props.min);
    hi.value = clamp(props.high ?? props.max);
  },
  { immediate: true },
);

function onLow(e: Event) {
  const input = e.target as HTMLInputElement;
  lo.value = Math.min(Number(input.value), hi.value);
  input.value = String(lo.value);
}

function onHigh(e: Event) {
  const input = e.target as HTMLInputElement;
  hi.value = Math.max(Number(input.value), lo.value);
  input.value = String(hi.value);
}

function commit() {
  emit('change', lo.value <= props.min ? null : lo.value, hi.value >= props.max ? null : hi.value);
}

const pct = (n: number) => ((n - props.min) / (props.max - props.min)) * 100;
const fill = computed(() => ({ left: `${pct(lo.value)}%`, right: `${100 - pct(hi.value)}%` }));
const summary = computed(() => {
  if (lo.value <= props.min && hi.value >= props.max) return 'Any';
  return `${props.format(lo.value)} – ${props.format(hi.value)}`;
});
</script>

<template>
  <div class="range">
    <div class="range-head">
      <span class="range-label">{{ label }}</span>
      <span class="range-value">{{ summary }}</span>
    </div>
    <div class="track">
      <div class="fill" :style="fill"></div>
      <input
        type="range"
        :min="min"
        :max="max"
        :step="step"
        :value="lo"
        :aria-label="`${label} minimum`"
        :aria-valuetext="format(lo)"
        @input="onLow"
        @change="commit"
      />
      <input
        type="range"
        :min="min"
        :max="max"
        :step="step"
        :value="hi"
        :aria-label="`${label} maximum`"
        :aria-valuetext="format(hi)"
        @input="onHigh"
        @change="commit"
      />
    </div>
    <div class="range-ends">
      <span>{{ format(min) }}</span>
      <span>{{ format(max) }}</span>
    </div>
  </div>
</template>

<style scoped>
.range {
  margin-top: 12px;
}

.range-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 10px;
}

.range-label {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--muted);
}

.range-value {
  font-size: 14px;
  font-weight: 700;
  text-align: right;
}

.track {
  position: relative;
  height: 24px;
}

.track::before,
.fill {
  content: '';
  position: absolute;
  top: 50%;
  height: 4px;
  transform: translateY(-50%);
  border-radius: 999px;
}

.track::before {
  left: 0;
  right: 0;
  background: var(--line);
}

.fill {
  background: var(--ink);
}

/* Both inputs span the track; only their thumbs take pointer events, so
   either handle can be grabbed wherever the other one sits. */
.track input {
  position: absolute;
  inset: 0;
  width: 100%;
  margin: 0;
  background: none;
  pointer-events: none;
  appearance: none;
  -webkit-appearance: none;
}

.track input::-webkit-slider-runnable-track {
  background: none;
}

.track input::-webkit-slider-thumb {
  -webkit-appearance: none;
  pointer-events: auto;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--bg);
  border: 2px solid var(--ink);
  cursor: grab;
}

.track input::-moz-range-thumb {
  pointer-events: auto;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--bg);
  border: 2px solid var(--ink);
  cursor: grab;
}

.track input:focus-visible::-webkit-slider-thumb {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

.track input:focus-visible::-moz-range-thumb {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

.range-ends {
  display: flex;
  justify-content: space-between;
  margin-top: 4px;
  font-size: 12px;
  color: var(--muted);
}
</style>
