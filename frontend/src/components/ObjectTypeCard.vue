<!-- frontend/src/components/ObjectTypeCard.vue -->
<script setup lang="ts">
import { en } from '@/lib/labels';
import { computed } from 'vue';
import { RouterLink } from 'vue-router';
import type { ObjectType } from '@/types/objectType';
import { formatListingCount, typeIcon, typePriceRange, typeSizeRange } from '@/lib/derived';

// activeCount: active listings of this type, counted from the loaded houses.
const props = defineProps<{ objectType: ObjectType; activeCount: number }>();

const priceRange = computed(() => typePriceRange(props.objectType));
const sizeRange = computed(() => typeSizeRange(props.objectType));

const listingsLink = computed(() => `/listings?types=${props.objectType.typeId}`);
const detailLink = computed(() => `/types/${props.objectType.typeId}`);
</script>

<template>
  <div class="ot-card">
    <div class="ot-icon" aria-hidden="true">{{ typeIcon(objectType.typeId) }}</div>
    <div class="ot-body">
      <h3 class="ot-name">{{ en(objectType.displayName) ?? objectType.typeId }}</h3>
      <p class="ot-count">{{ formatListingCount(activeCount) }}</p>
      <p v-if="priceRange" class="ot-meta">{{ priceRange }}</p>
      <p v-if="sizeRange" class="ot-meta">{{ sizeRange }}</p>
    </div>
    <div class="ot-actions">
      <RouterLink :to="listingsLink" class="btn solid ot-btn">Show listings</RouterLink>
      <RouterLink :to="detailLink" class="ot-link">More info →</RouterLink>
    </div>
  </div>
</template>

<style scoped>
.ot-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px 20px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-lg);
  box-shadow: var(--shadow-card);
  transition: box-shadow 0.15s, border-color 0.15s;
}

.ot-card:hover {
  box-shadow: var(--shadow-lift);
  border-color: var(--line-strong);
}

.ot-icon {
  font-size: 28px;
  line-height: 1;
}

.ot-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
}

.ot-name {
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 900;
  margin: 0;
  color: var(--ink);
}

.ot-count {
  font-size: 13px;
  font-weight: 700;
  color: var(--accent);
  margin: 0;
}

.ot-meta {
  font-size: 12px;
  color: var(--muted);
  margin: 0;
}

.ot-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ot-btn {
  text-align: center;
  padding: 10px 16px;
  font-size: 14px;
}

.ot-link {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-soft);
  text-align: center;
  padding: 4px 0;
}

.ot-link:hover {
  color: var(--ink);
}
</style>
