<script setup lang="ts">
import { en } from '@/lib/labels';
import { computed, nextTick, onMounted, onBeforeUnmount, ref, watch } from 'vue';
import { useHouses } from '@/composables/useHouses';
import { useFilters, filterHouses, sortHouses, defaultFilters, type GallerySize, type ViewMode } from '@/composables/useFilters';
import { useCriteria } from '@/composables/useCriteria';
import HouseGalleryCard from '@/components/HouseGalleryCard.vue';
import CriterionIcon from '@/components/CriterionIcon.vue';
import SearchBar from '@/components/SearchBar.vue';
import QuickFilters from '@/components/QuickFilters.vue';
import HouseCard from '@/components/HouseCard.vue';
import HouseGridCard from '@/components/HouseGridCard.vue';
import HouseAirbnbCard from '@/components/HouseAirbnbCard.vue';
import HouseMap from '@/components/HouseMap.vue';
import FilterSheet from '@/components/FilterSheet.vue';
import { formatRelative } from '@/lib/format';
import TypeSelectorRow from '@/components/TypeSelectorRow.vue';
import { useObjectTypes } from '@/composables/useObjectTypes';

const { houses, freshness, load, loading, error } = useHouses();
const { objectTypes, load: loadObjectTypes } = useObjectTypes();
const { filters, update, toggleArray, activeCount } = useFilters();
const { byKey: criteriaByKey } = useCriteria();

const sheetOpen = ref(false);
const hoverId = ref<number | null>(null);
const sentinel = ref<HTMLDivElement | null>(null);
// Rendered in batches; 24 fills whole rows at 1, 2, 3, 4 or 6 columns.
const PAGE = 24;
const visibleCount = ref(PAGE);

let sentinelObserver: IntersectionObserver | null = null;

onMounted(() => {
  load();
  loadObjectTypes();
  sentinelObserver = new IntersectionObserver(
    (entries) => {
      if (entries[0]?.isIntersecting) visibleCount.value += PAGE;
    },
    { rootMargin: '200px' },
  );
});

onBeforeUnmount(() => {
  sentinelObserver?.disconnect();
});

watch(sentinel, (el) => {
  if (el && sentinelObserver) sentinelObserver.observe(el);
});

const filtered = computed(() => {
  const now = Date.now();
  const matched = filterHouses(houses.value, filters.value, now);
  return sortHouses(matched, filters.value.sort, now);
});

watch(filtered, () => {
  visibleCount.value = PAGE;
});

// The observer only reports changes: when a batch of small cards leaves the
// sentinel still in view, observe it afresh so the next batch is requested.
watch(visibleCount, async () => {
  await nextTick();
  const el = sentinel.value;
  if (el && sentinelObserver) {
    sentinelObserver.unobserve(el);
    sentinelObserver.observe(el);
  }
});

const visibleHouses = computed(() => filtered.value.slice(0, visibleCount.value));

const summaryParts = computed(() => {
  const f = filters.value;
  // The type filter is always stated: the default view is narrowed to one type,
  // so "all listings" would be untrue whenever a type is selected.
  const typeNames = f.types.map((t) => en(objectTypes.value.find((ot) => ot.typeId === t)?.displayName ?? null) ?? t);
  const parts: string[] = [typeNames.length ? typeNames.join(', ') : 'all types'];
  if (f.cities.length) parts.push(f.cities.join(', '));
  if (f.rooms.length) parts.push(`${f.rooms.join(', ')} rooms`);
  if (f.rentMin != null || f.rentMax != null) parts.push(`rent ${f.rentMin ?? '–'}–${f.rentMax ?? '–'} kr`);
  if (f.deadline !== 'all') parts.push(`deadline ${f.deadline.replace('next', 'in ')}`);
  if (f.hasFloorplan) parts.push('floor plan');
  return parts.join(' · ');
});

const viewModes: Array<{ key: ViewMode; label: string }> = [
  { key: 'gallery', label: 'Gallery' },
  { key: 'list', label: 'List' },
  { key: 'grid', label: 'Grid' },
  { key: 'split', label: 'Split' },
];

const sizes: Array<{ key: GallerySize; label: string; icon: string }> = [
  { key: 's', label: 'Small thumbnails', icon: 'M4 4h4v4H4zM10 4h4v4h-4zM16 4h4v4h-4zM4 10h4v4H4zM10 10h4v4h-4zM16 10h4v4h-4zM4 16h4v4H4zM10 16h4v4h-4zM16 16h4v4h-4z' },
  { key: 'm', label: 'Medium thumbnails', icon: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z' },
  { key: 'l', label: 'Large thumbnails', icon: 'M4 4h16v16H4z' },
];

// Selected criteria as removable chips; a key the current backend does not
// describe still shows (by key), so a shared link stays undoable.
const activeCriteria = computed(() =>
  filters.value.criteria.map((key) => ({ key, label: criteriaByKey.value.get(key)?.label ?? key })),
);

const view = computed<ViewMode>(() => filters.value.view);
const lastFetched = computed(() => formatRelative(freshness.value?.toISOString() ?? null));
const isSplit = computed(() => view.value === 'split');

function setView(mode: ViewMode) {
  visibleCount.value = PAGE;
  update({ view: mode });
}

// Empty-state shortcut: every filter off, but view, size and order stay.
function clearFilters() {
  const { view, size, sort } = filters.value;
  update({ ...defaultFilters, view, size, sort });
}

function setQuery(q: string) {
  update({ q });
}
</script>

<template>
  <div class="listings" :class="{ 'is-split': isSplit }">
    <div class="page-inner">
      <header class="head">
        <div>
          <span class="kicker">Search the city</span>
          <h1 class="display headline">
            Find a home<span class="dot"></span>
          </h1>
        </div>
        <span class="mono updated">Updated {{ lastFetched }}</span>
      </header>

      <SearchBar :model-value="filters.q" @update:model-value="setQuery" @open-filters="sheetOpen = true" />
      <TypeSelectorRow />
      <QuickFilters :value="filters.preset" @update="(v) => update({ preset: v })" />

      <div class="bar">
        <div class="summary">
          <strong>{{ filtered.length }} {{ filtered.length === 1 ? 'listing matches' : 'listings match' }}</strong>
          <span class="meta">{{ summaryParts }}</span>
          <ul v-if="activeCriteria.length" class="active-crits" aria-label="Feature filters">
            <li v-for="c in activeCriteria" :key="c.key">
              <button type="button" class="crit-chip" :aria-label="`Remove filter: ${c.label}`" @click="toggleArray('criteria', c.key)">
                <CriterionIcon :name="c.key" />
                <span>{{ c.label }}</span>
                <svg class="x" viewBox="0 0 24 24" aria-hidden="true"><path d="M18 6 6 18M6 6l12 12" /></svg>
              </button>
            </li>
          </ul>
        </div>
        <div class="bar-right">
          <button
            type="button"
            class="filter-btn"
            :class="{ 'has-active': activeCount > 0 }"
            @click="sheetOpen = true"
            aria-label="Open filters"
          >
            <svg viewBox="0 0 24 24"><path d="M4 7h16" /><path d="M7 12h10" /><path d="M10 17h4" /></svg>
            Filters
            <span v-if="activeCount" class="badge">{{ activeCount }}</span>
          </button>
          <div class="view-switch" role="tablist" aria-label="View mode">
            <button
              v-for="mode in viewModes"
              :key="mode.key"
              type="button"
              role="tab"
              :aria-selected="view === mode.key"
              :class="{ active: view === mode.key }"
              @click="setView(mode.key)"
            >
              {{ mode.label }}
            </button>
          </div>
          <div v-if="view === 'gallery'" class="size-switch" role="group" aria-label="Thumbnail size">
            <button
              v-for="s in sizes"
              :key="s.key"
              type="button"
              :class="{ active: filters.size === s.key }"
              :aria-pressed="filters.size === s.key"
              :aria-label="s.label"
              :title="s.label"
              @click="update({ size: s.key })"
            >
              <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="s.icon" /></svg>
            </button>
          </div>
        </div>
      </div>

      <!-- Empty state and list/grid views stay inside page-inner -->
      <section v-if="filtered.length === 0 && !loading" class="empty">
        <h3>No listings match these filters.</h3>
        <p>Try widening your range or clearing the active filters.</p>
        <button type="button" class="btn ghost" @click="clearFilters">
          Clear filters
        </button>
      </section>

      <section v-else-if="view === 'gallery'" :class="['gallery-stack', `size-${filters.size}`]">
        <HouseGalleryCard v-for="h in visibleHouses" :key="h.internalId" :house="h" :size="filters.size" :prefer="filters.criteria" />
        <div ref="sentinel" class="sentinel" aria-hidden="true" />
      </section>

      <section v-else-if="view === 'list'" class="list-stack">
        <HouseCard
          v-for="h in visibleHouses"
          :key="h.internalId"
          :house="h"
          :highlighted="hoverId === h.internalId"
          @mouseenter="hoverId = h.internalId"
          @mouseleave="hoverId = null"
        />
        <div ref="sentinel" class="sentinel" aria-hidden="true" />
      </section>

      <section v-else-if="view === 'grid'" class="grid-stack">
        <HouseGridCard v-for="h in visibleHouses" :key="h.internalId" :house="h" />
        <div ref="sentinel" class="sentinel" aria-hidden="true" />
      </section>

      <div v-if="loading && houses.length === 0" class="state-pad">Loading listings…</div>
      <div v-if="error" class="state-pad error">Couldn't load listings: {{ error }}</div>
    </div>

    <!-- Split view – full-width, outside page-inner -->
    <section v-if="view === 'split' && filtered.length > 0" class="split-airbnb">
      <div class="split-left">
        <HouseAirbnbCard
          v-for="h in visibleHouses"
          :key="h.internalId"
          :house="h"
          :highlighted="hoverId === h.internalId"
          @mouseenter="hoverId = h.internalId"
          @mouseleave="hoverId = null"
        />
        <div ref="sentinel" class="sentinel" aria-hidden="true" />
      </div>
      <div class="split-right">
        <HouseMap
          :houses="filtered"
          :highlight-id="hoverId"
          height="100%"
          @hover="(id) => (hoverId = id)"
        />
      </div>
    </section>

    <FilterSheet :open="sheetOpen" :match-count="filtered.length" @close="sheetOpen = false" />
  </div>
</template>

<style scoped>
/* Base: same as .page but controlled here */
.listings {
  width: 100%;
  max-width: var(--page-max);
  margin: 0 auto;
  padding: clamp(20px, 4vw, 48px) var(--page-pad) 96px;
}

.listings.is-split {
  max-width: 100%;
  padding: 0;
}

.page-inner {
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.is-split .page-inner {
  width: 100%;
  max-width: var(--page-max);
  margin: 0 auto;
  padding: clamp(20px, 4vw, 48px) var(--page-pad) 24px;
}

/* ---- Split layout ---- */
.split-airbnb {
  display: grid;
  grid-template-columns: minmax(360px, 50%) minmax(0, 1fr);
  gap: 0;
  align-items: start;
}

.split-left {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
  padding: 20px var(--page-pad) 48px;
  align-content: start;
}

.split-right {
  position: sticky;
  top: 66px; /* .app-header: 30px logo + 2×18px padding */
  height: calc(100dvh - 66px);
}

.split-right :deep(.house-map) {
  height: 100%;
  border-radius: 0;
  border: none;
  border-left: 1px solid var(--line);
}

.sentinel {
  grid-column: 1 / -1;
  height: 1px;
}

/* ---- Shared (list/grid) ---- */
.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 24px;
}

.headline {
  font-size: clamp(56px, 8vw, 110px);
  line-height: 0.92;
}

.updated {
  white-space: nowrap;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  font-size: 11px;
}

.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);
}

.summary {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.summary strong {
  font-size: 18px;
  font-weight: 700;
}

.summary .meta {
  font-size: 12px;
  color: var(--muted);
  text-transform: lowercase;
  letter-spacing: 0.02em;
}

.bar-right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}

.filter-btn {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px 10px 14px;
  background: var(--surface-2);
  border: 1px solid var(--line);
  border-radius: var(--r-pill);
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.filter-btn svg {
  width: 16px;
  height: 16px;
  stroke: currentColor;
  fill: none;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.filter-btn:hover {
  background: var(--bg-soft);
}

.filter-btn.has-active {
  background: var(--ink);
  color: var(--white);
  border-color: var(--ink);
}

.filter-btn .badge {
  margin-left: 4px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 7px;
  border-radius: 999px;
  background: var(--accent);
  color: var(--white);
  font-size: 11px;
  font-weight: 700;
}

.view-switch {
  display: inline-flex;
  padding: 4px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-pill);
}

.view-switch button {
  padding: 8px 18px;
  border-radius: var(--r-pill);
  background: transparent;
  border: none;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-soft);
}

.view-switch button.active {
  background: var(--ink);
  color: var(--white);
}

.list-stack {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.gallery-stack {
  /* Columns come from the container width: about 6 / 4 / 3 per row on a
     wide desktop; the 50% cap keeps two columns of small and medium cards
     on a phone, where large ones go full width. */
  --gallery-gap: 18px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(var(--card-min), 1fr));
  gap: var(--gallery-gap);
}

.gallery-stack.size-s {
  --gallery-gap: 14px;
  --card-min: min(190px, calc(50% - var(--gallery-gap) / 2));
}

.gallery-stack.size-m {
  --card-min: min(280px, calc(50% - var(--gallery-gap) / 2));
}

.gallery-stack.size-l {
  --card-min: min(340px, 100%);
}

.active-crits {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
}

.active-crits li {
  max-width: 100%;
}

.crit-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 5px 8px 5px 10px;
  border-radius: var(--r-pill);
  border: 1px solid var(--ink);
  background: var(--ink);
  color: var(--white);
  font-size: 12px;
  font-weight: 600;
  text-align: start;
}

.crit-chip:hover {
  background: var(--ink-soft);
}

.crit-chip .x {
  width: 14px;
  height: 14px;
  flex: none;
  stroke: currentColor;
  fill: none;
  stroke-width: 2;
  stroke-linecap: round;
  opacity: 0.75;
}

.size-switch {
  display: inline-flex;
  padding: 4px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-pill);
}

.size-switch button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 32px;
  border-radius: var(--r-pill);
  background: transparent;
  border: none;
  color: var(--ink-soft);
}

.size-switch button.active {
  background: var(--ink);
  color: var(--white);
}

.size-switch svg {
  width: 16px;
  height: 16px;
  stroke: currentColor;
  fill: none;
  stroke-width: 1.8;
  stroke-linejoin: round;
}

.grid-stack {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(280px, 100%), 1fr));
  gap: 22px;
}

.empty {
  padding: 56px;
  text-align: center;
  background: var(--surface);
  border: 1px dashed var(--line-strong);
  border-radius: var(--r-lg);
}

.empty h3 {
  font-family: var(--font-display);
  font-size: 28px;
  margin: 0;
  font-weight: 900;
}

.empty p {
  color: var(--muted);
  margin: 8px 0 18px;
}

.state-pad {
  padding: 32px 0;
  color: var(--muted);
  text-align: center;
}

.state-pad.error {
  color: var(--accent);
}

@media (max-width: 980px) {
  .split-airbnb {
    grid-template-columns: minmax(0, 1fr);
  }
  .split-right {
    position: relative;
    top: 0;
    height: 60vw;
    min-height: 360px;
  }
  .split-right :deep(.house-map) {
    border: 1px solid var(--line);
    border-radius: var(--r-lg);
    height: 100%;
  }
}

@media (max-width: 600px) {
  .split-left {
    grid-template-columns: minmax(0, 1fr);
  }
  .head {
    flex-direction: column;
    align-items: flex-start;
  }
  .bar {
    flex-direction: column;
    align-items: stretch;
  }
  .bar-right {
    justify-content: space-between;
    gap: 10px;
  }
  /* The view switch takes its own full-width row; filters and the size
     control share the row below it. */
  .view-switch {
    order: -1;
    flex: 1 1 100%;
  }
  .view-switch button {
    flex: 1;
    padding: 8px 6px;
  }
}
</style>
