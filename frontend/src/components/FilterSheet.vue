<script setup lang="ts">
import { en } from '@/lib/labels';
import { computed, watch, onBeforeUnmount, onMounted } from 'vue';
import { useFilters, type DeadlinePreset, type SortKey } from '@/composables/useFilters';
import { useHouses } from '@/composables/useHouses';
import { useObjectTypes } from '@/composables/useObjectTypes';
import { floorKey, floorOrder, sliderBounds } from '@/lib/derived';
import RangeSlider from '@/components/RangeSlider.vue';
import CriterionIcon from '@/components/CriterionIcon.vue';
import { groupCriteria, useCriteria } from '@/composables/useCriteria';

const props = defineProps<{ open: boolean; matchCount: number }>();
const emit = defineEmits<{ (e: 'close'): void }>();

const { filters, update, reset, toggleArray, activeCount } = useFilters();
const { cities, houses } = useHouses();
const { objectTypes, load: loadObjectTypes } = useObjectTypes();
onMounted(() => loadObjectTypes());

const roomChoices = [1, 2, 3, 4, 5];
const deadlinePresets: Array<{ key: DeadlinePreset; label: string }> = [
  { key: 'all', label: 'Any deadline' },
  { key: 'today', label: 'Today or earlier' },
  { key: 'next3', label: 'Next 3 days' },
  { key: 'next7', label: 'Next 7 days' },
  { key: 'month', label: 'This month' },
];

const sortChoices: Array<{ key: SortKey; label: string }> = [
  { key: 'deadline', label: 'Deadline soonest' },
  { key: 'newest', label: 'Newest first' },
  { key: 'rentLow', label: 'Rent: low → high' },
  { key: 'rentHigh', label: 'Rent: high → low' },
  { key: 'areaLarge', label: 'Area: large → small' },
  { key: 'areaSmall', label: 'Area: small → large' },
  { key: 'cppLow', label: 'Cost per m²: low → high' },
  { key: 'queueLow', label: 'Queue points: low → high' },
  { key: 'queueHigh', label: 'Queue points: high → low' },
  { key: 'roomsMany', label: 'Most rooms first' },
];

// Slider ranges and floor choices come from the listings of the selected
// types, so parking rents do not stretch the scale for homes.
const typedHouses = computed(() =>
  filters.value.types.length ? houses.value.filter((h) => filters.value.types.includes(h.type ?? '')) : houses.value,
);
const values = (pick: (h: (typeof houses.value)[number]) => number | null) =>
  typedHouses.value.map(pick).filter((v): v is number => v != null);
const areaBounds = computed(() => sliderBounds(values((h) => h.area)));
const rentBounds = computed(() => sliderBounds(values((h) => h.rent)));
const queueBounds = computed(() => sliderBounds(values((h) => h.queuePoints)));

const fmtArea = (n: number) => `${n} m²`;
const fmtRent = (n: number) => `${n.toLocaleString('sv-SE')} kr`;
const fmtQueue = (n: number) => `${n.toLocaleString('sv-SE')} p`;

const floorChoices = computed(() => {
  const byKey = new Map<string, string>();
  for (const h of typedHouses.value) {
    const key = floorKey(h);
    if (key && !byKey.has(key)) byKey.set(key, h.floorDisplayName as string);
  }
  return [...byKey].map(([key, label]) => ({ key, label })).sort((a, b) => floorOrder(a.key) - floorOrder(b.key));
});

// Criteria chips with how many listings of the selected types carry each.
// A chip nobody carries is left out unless it is selected (so it can be undone).
const { criteria } = useCriteria();
const criteriaGroups = computed(() => {
  const counts = new Map<string, number>();
  for (const h of typedHouses.value) for (const key of h.criteria ?? []) counts.set(key, (counts.get(key) ?? 0) + 1);
  const shown = criteria.value
    .map((c) => ({ ...c, count: counts.get(c.key) ?? 0 }))
    .filter((c) => c.count > 0 || filters.value.criteria.includes(c.key));
  return groupCriteria(shown);
});

const titleId = computed(() => `filter-sheet-title-${Math.random().toString(36).slice(2, 8)}`);

function handleEscape(e: KeyboardEvent) {
  if (e.key === 'Escape' && props.open) emit('close');
}

watch(
  () => props.open,
  (open) => {
    if (typeof document === 'undefined') return;
    if (open) {
      document.body.style.overflow = 'hidden';
      document.addEventListener('keydown', handleEscape);
    } else {
      document.body.style.overflow = '';
      document.removeEventListener('keydown', handleEscape);
    }
  },
);

onBeforeUnmount(() => {
  if (typeof document !== 'undefined') {
    document.body.style.overflow = '';
    document.removeEventListener('keydown', handleEscape);
  }
});
</script>

<template>
  <div v-if="open" class="filter-overlay" role="dialog" aria-modal="true" :aria-labelledby="titleId" @click.self="emit('close')">
    <aside class="filter-sheet">
      <header class="head">
        <div>
          <span class="kicker">Full filters {{ activeCount ? `· ${activeCount} active` : '' }}</span>
          <h2 :id="titleId">Refine search</h2>
        </div>
        <button class="icon-btn" type="button" aria-label="Close filters" @click="emit('close')">
          <svg viewBox="0 0 24 24"><path d="M18 6 6 18M6 6l12 12" /></svg>
        </button>
      </header>

      <div class="scroll">
        <section class="group">
          <h3>Type</h3>
          <div class="pill-row">
            <button
              type="button"
              :class="['pill', { active: filters.types.length === 0 }]"
              @click="update({ types: [] })"
            >
              All types
            </button>
            <button
              v-for="ot in objectTypes"
              :key="ot.typeId"
              type="button"
              :class="['pill', { active: filters.types.length > 0 && filters.types.includes(ot.typeId) }]"
              @click="update({ types: filters.types.includes(ot.typeId) ? filters.types.filter(t => t !== ot.typeId) : [...filters.types, ot.typeId] })"
            >
              {{ en(ot.displayName) ?? ot.typeId }}
            </button>
          </div>
        </section>
        <section class="group">
          <h3>Location</h3>
          <div class="pill-row">
            <button
              v-for="city in cities"
              :key="city"
              type="button"
              :class="['pill', { active: filters.cities.includes(city) }]"
              @click="toggleArray('cities', city)"
            >
              {{ city }}
            </button>
          </div>
        </section>

        <section class="group">
          <h3>Property</h3>
          <div class="pill-row">
            <button
              v-for="r in roomChoices"
              :key="r"
              type="button"
              :class="['pill', { active: filters.rooms.includes(r) }]"
              @click="toggleArray('rooms', r)"
            >
              {{ r }} room{{ r === 1 ? '' : 's' }}
            </button>
          </div>
          <RangeSlider
            v-if="areaBounds"
            label="Area"
            v-bind="areaBounds"
            :low="filters.areaMin"
            :high="filters.areaMax"
            :format="fmtArea"
            @change="(lo, hi) => update({ areaMin: lo, areaMax: hi })"
          />
        </section>

        <section v-if="floorChoices.length" class="group">
          <h3>Floor</h3>
          <div class="pill-row">
            <button
              v-for="fl in floorChoices"
              :key="fl.key"
              type="button"
              :class="['pill', { active: filters.floors.includes(fl.key) }]"
              @click="toggleArray('floors', fl.key)"
            >
              {{ en(fl.label) }}
            </button>
          </div>
        </section>

        <section v-if="criteriaGroups.length" class="group" aria-labelledby="criteria-title">
          <h3 id="criteria-title">Features and surroundings</h3>
          <div v-for="g in criteriaGroups" :key="g.group" class="crit-group">
            <h4>{{ g.title }}</h4>
            <div class="pill-row">
              <button
                v-for="c in g.items"
                :key="c.key"
                type="button"
                :class="['pill', 'crit-pill', { active: filters.criteria.includes(c.key) }]"
                :aria-pressed="filters.criteria.includes(c.key)"
                :aria-label="`${c.label}, ${c.count} listing${c.count === 1 ? '' : 's'}`"
                @click="toggleArray('criteria', c.key)"
              >
                <CriterionIcon :name="c.key" />
                {{ c.label }}
                <span class="count" aria-hidden="true">{{ c.count }}</span>
              </button>
            </div>
          </div>
          <p class="empty-note">Tagged automatically from each listing's features and description, so check the listing to be sure.</p>
        </section>

        <section class="group">
          <h3>Cost</h3>
          <RangeSlider
            v-if="rentBounds"
            label="Monthly rent"
            v-bind="rentBounds"
            :low="filters.rentMin"
            :high="filters.rentMax"
            :format="fmtRent"
            @change="(lo, hi) => update({ rentMin: lo, rentMax: hi })"
          />
          <p v-else class="empty-note">No rents to compare for these types.</p>
        </section>

        <section class="group">
          <h3>Queue pressure</h3>
          <RangeSlider
            v-if="queueBounds"
            label="Queue points cut-off"
            v-bind="queueBounds"
            :low="filters.queueMin"
            :high="filters.queueMax"
            :format="fmtQueue"
            @change="(lo, hi) => update({ queueMin: lo, queueMax: hi })"
          />
          <p v-else class="empty-note">No queue cut-offs published yet for these types.</p>
          <label class="toggle">
            <input type="checkbox" :checked="filters.includeUnknownQueue" @change="update({ includeUnknownQueue: ($event.target as HTMLInputElement).checked })" />
            <span>Include listings with no queue data</span>
          </label>
        </section>

        <section class="group">
          <h3>Deadline</h3>
          <div class="pill-row">
            <button
              v-for="d in deadlinePresets"
              :key="d.key"
              type="button"
              :class="['pill', { active: filters.deadline === d.key }]"
              @click="update({ deadline: d.key })"
            >
              {{ d.label }}
            </button>
          </div>
        </section>

        <section class="group">
          <h3>Content quality</h3>
          <label class="toggle">
            <input type="checkbox" :checked="filters.hasFloorplan" @change="update({ hasFloorplan: ($event.target as HTMLInputElement).checked })" />
            <span>Has floor plan</span>
          </label>
          <label class="toggle">
            <input type="checkbox" :checked="(filters.minImages ?? 0) >= 3" @change="update({ minImages: ($event.target as HTMLInputElement).checked ? 3 : null })" />
            <span>At least 3 images</span>
          </label>
          <label class="toggle">
            <input type="checkbox" :checked="filters.hasDescription" @change="update({ hasDescription: ($event.target as HTMLInputElement).checked })" />
            <span>Has description</span>
          </label>
        </section>

        <section class="group">
          <h3>Sort</h3>
          <label class="field full">
            <span>Order results by</span>
            <select :value="filters.sort" @change="update({ sort: ($event.target as HTMLSelectElement).value as SortKey })">
              <option v-for="opt in sortChoices" :key="opt.key" :value="opt.key">{{ opt.label }}</option>
            </select>
          </label>
        </section>
      </div>

      <footer class="actions">
        <button type="button" class="btn ghost" @click="reset">Reset all</button>
        <button type="button" class="btn accent" @click="emit('close')">Show {{ matchCount }} listings</button>
      </footer>
    </aside>
  </div>
</template>

<style scoped>
.filter-overlay {
  position: fixed;
  inset: 0;
  z-index: 80;
  background: rgba(20, 17, 13, 0.45);
  backdrop-filter: blur(4px);
  display: flex;
  justify-content: flex-end;
}

.filter-sheet {
  width: min(440px, 100%);
  background: var(--bg);
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--line);
  box-shadow: var(--shadow-lift);
  animation: slide-in 0.25s ease;
}

@keyframes slide-in {
  from {
    transform: translateX(20px);
    opacity: 0;
  }
  to {
    transform: translateX(0);
    opacity: 1;
  }
}

.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding: 22px 24px 14px;
  border-bottom: 1px solid var(--line);
}

.head h2 {
  margin: 6px 0 0;
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 900;
  letter-spacing: -0.02em;
}

.scroll {
  flex: 1;
  overflow-y: auto;
  padding: 4px 24px 24px;
}

.group {
  padding: 18px 0;
  border-bottom: 1px solid var(--line);
}

.group:last-child {
  border-bottom: none;
}

.group h3 {
  font-size: 14px;
  font-weight: 700;
  margin: 0 0 12px;
}

.pill-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  background: var(--surface-2);
  border: 1px solid var(--line);
  border-radius: var(--r-md);
  padding: 8px 12px;
}

.field.full {
  grid-column: 1 / -1;
}

.field > span {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--muted);
}

.field input,
.field select {
  border: none;
  background: transparent;
  outline: none;
  font-size: 14px;
  font-weight: 600;
  padding: 2px 0;
  /* Inputs have an intrinsic width (~20ch) that would otherwise set the
     field's minimum width and push the min/max pair out of the sheet. */
  width: 100%;
  min-width: 0;
}

.crit-group + .crit-group {
  margin-top: 14px;
}

.crit-group h4 {
  margin: 0 0 8px;
  font-family: var(--font-mono);
  font-size: 10px;
  font-weight: 500;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--muted);
}

.crit-pill {
  /* A long label wraps inside the chip instead of widening the sheet. */
  max-width: 100%;
  text-align: start;
}

.crit-pill .count {
  font-family: var(--font-mono);
  font-size: 11px;
  opacity: 0.65;
}

.group .crit-group ~ .empty-note {
  margin-top: 14px;
}

.empty-note {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}

.toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  font-size: 14px;
}

.toggle input {
  width: 18px;
  height: 18px;
  accent-color: var(--accent);
}

.actions {
  display: flex;
  gap: 10px;
  padding: 16px 24px 24px;
  border-top: 1px solid var(--line);
  background: var(--bg);
}

.actions .btn {
  flex: 1;
}

@media (max-width: 600px) {
  .filter-sheet {
    width: 100%;
  }
  .head h2 {
    font-size: 24px;
  }
}
</style>
