<script setup lang="ts">
import { en } from '@/lib/labels';
import { computed } from 'vue';
import { RouterLink } from 'vue-router';
import type { House } from '@/types/house';
import type { GallerySize } from '@/composables/useFilters';
import { houseCriteria } from '@/composables/useCriteria';
import ListingImage from './ListingImage.vue';
import SaveButton from './SaveButton.vue';
import CriterionIcon from './CriterionIcon.vue';
import { galleryImages, locationLabel, shortHeadline } from '@/lib/derived';
import { daysUntil, formatArea, formatCountdown, formatRent, formatRooms } from '@/lib/format';
import parkingPlaceholder from '@/assets/parking-placeholder.png';

// Photo-first card for the gallery view. Small shows photo, title, rent and
// deadline; medium and large add size, location and up to three criteria.
const props = defineProps<{ house: House; size: GallerySize; prefer?: string[] }>();

const MAX_CRITERIA = 3;

const headline = computed(() => shortHeadline(props.house));
const location = computed(() => locationLabel(props.house));
const detailRoute = computed(() => ({ name: 'detail' as const, params: { internalId: String(props.house.internalId) } }));
const isParking = computed(() => (props.house.type ?? '').toLowerCase() === 'parking');
const image = computed(() => galleryImages(props.house)[0] ?? (isParking.value ? parkingPlaceholder : null));
const typeLabel = computed(() => {
  const t = props.house.type ?? '';
  if (t.toLowerCase() === 'residential' || t === '') return null;
  return en(props.house.rentalObjectType) ?? t;
});

const days = computed(() => daysUntil(props.house.applicationDeadline));
const deadlineClass = computed(() => {
  if (days.value == null) return 'none';
  if (days.value < 0) return 'passed';
  if (days.value <= 3) return 'soon';
  return '';
});

const facts = computed(() =>
  [props.house.area != null ? formatArea(props.house.area) : null, props.house.rooms != null ? formatRooms(props.house.rooms) : null]
    .filter(Boolean)
    .join(' · '),
);

// The criteria the user filters on come first, then display order.
const allCriteria = computed(() => {
  const list = houseCriteria(props.house);
  const prefer = props.prefer ?? [];
  if (prefer.length === 0) return list;
  return [...list.filter((c) => prefer.includes(c.key)), ...list.filter((c) => !prefer.includes(c.key))];
});
const shownCriteria = computed(() => allCriteria.value.slice(0, MAX_CRITERIA));
const moreCriteria = computed(() => allCriteria.value.length - shownCriteria.value.length);
</script>

<template>
  <RouterLink :to="detailRoute" :class="['gallery-card', `size-${size}`]">
    <div class="media">
      <ListingImage :src="image" :alt="headline" loading="lazy" decoding="async" />
      <span v-if="typeLabel" class="type-badge">{{ typeLabel }}</span>
      <span v-if="house.applicationDeadline" :class="['deadline', deadlineClass]">{{ formatCountdown(house.applicationDeadline) }}</span>
      <div class="save-overlay">
        <SaveButton :internal-id="house.internalId" :label="headline" />
      </div>
    </div>
    <div class="body">
      <h3 class="title">{{ headline }}</h3>
      <p class="price">
        <b>{{ formatRent(house.rent) }}</b>
        <span v-if="size !== 's' && facts" class="facts"> · {{ facts }}</span>
      </p>
      <p v-if="size !== 's' && location" class="loc">{{ location }}</p>
      <ul v-if="size !== 's' && shownCriteria.length" class="crits" aria-label="Highlights">
        <li v-for="c in shownCriteria" :key="c.key">
          <CriterionIcon :name="c.key" />
          <span>{{ c.label }}</span>
        </li>
        <li v-if="moreCriteria > 0" class="more" :aria-label="`${moreCriteria} more`">+{{ moreCriteria }}</li>
      </ul>
    </div>
  </RouterLink>
</template>

<style scoped>
.gallery-card {
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  overflow: hidden;
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
  /* The card's own width (not the viewport) decides how dense its text is. */
  container-type: inline-size;
}

.gallery-card:hover {
  transform: translateY(-3px);
  border-color: var(--line-strong);
  box-shadow: var(--shadow-card);
}

.gallery-card.size-s {
  border-radius: var(--r-md);
}

.media {
  position: relative;
  aspect-ratio: 4 / 3;
  background: var(--bg-soft);
}

.media > :deep(img) {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.save-overlay {
  position: absolute;
  top: 8px;
  right: 8px;
  z-index: 2;
}

.type-badge,
.deadline {
  position: absolute;
  left: 8px;
  max-width: calc(100% - 16px);
  padding: 3px 9px;
  border-radius: var(--r-pill);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  pointer-events: none;
}

.type-badge {
  top: 10px;
  max-width: calc(100% - 60px);
  background: rgba(0, 0, 0, 0.62);
  color: var(--white);
}

.deadline {
  bottom: 8px;
  background: var(--surface-2);
  color: var(--ink);
  font-family: var(--font-mono);
  letter-spacing: 0.04em;
  box-shadow: 0 1px 6px rgba(20, 17, 13, 0.18);
}

.deadline.soon {
  background: var(--accent);
  color: var(--white);
}

.deadline.passed {
  color: var(--muted);
}

.body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px 16px;
  min-width: 0;
}

.size-s .body {
  padding: 10px 12px 12px;
  gap: 2px;
}

.size-l .body {
  padding: 16px 18px 20px;
  gap: 6px;
}

.title {
  margin: 0;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 900;
  letter-spacing: -0.01em;
  line-height: 1.1;
  color: var(--ink);
  overflow-wrap: break-word;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  overflow: hidden;
}

.size-s .title {
  font-size: 14px;
}

.size-l .title {
  font-size: 21px;
}

.price {
  margin: 2px 0 0;
  font-size: 13px;
  color: var(--ink-soft);
}

.price b {
  font-weight: 700;
  color: var(--ink);
}

.size-l .price {
  font-size: 14px;
}

.loc {
  margin: 0;
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.crits {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 6px 0 0;
  padding: 0;
  list-style: none;
}

.crits li {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  max-width: 100%;
  min-width: 0;
  padding: 3px 9px 3px 7px;
  border-radius: var(--r-pill);
  background: var(--bg-soft);
  font-size: 11px;
  font-weight: 600;
  color: var(--ink-soft);
}

.crits li span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.crits li.more {
  padding: 3px 8px;
  background: transparent;
  border: 1px solid var(--line);
  font-family: var(--font-mono);
  color: var(--muted);
}

/* A narrow card (two columns on a phone): smaller title and padding so a
   street name fits its line instead of breaking mid-word. */
@container (max-width: 220px) {
  .body,
  .size-s .body {
    padding: 10px 12px 12px;
  }
  .title,
  .size-s .title {
    font-size: 14px;
  }
  .price {
    font-size: 12px;
  }
  .crits {
    gap: 4px;
  }
  .save-overlay :deep(.save-btn) {
    width: 32px;
    height: 32px;
  }
  .save-overlay :deep(.save-btn svg) {
    width: 15px;
    height: 15px;
  }
  .crits li {
    padding: 2px 8px 2px 6px;
  }
}
</style>
