<!-- frontend/src/components/TypeMetaHeader.vue -->
<script setup lang="ts">
import { en } from '@/lib/labels';
import { computed } from 'vue';
import type { ObjectType } from '@/types/objectType';
import { typeIcon, typePriceRange, typeSizeRange } from '@/lib/derived';

// activeCount: active listings of this type, counted from the loaded houses.
const props = defineProps<{ objectType: ObjectType; activeCount: number }>();

const priceRange = computed(() => typePriceRange(props.objectType));
const sizeRange = computed(() => typeSizeRange(props.objectType));
</script>

<template>
  <header class="type-header">
    <div class="type-icon" aria-hidden="true">{{ typeIcon(objectType.typeId) }}</div>
    <div class="type-body">
      <span class="kicker">Property type</span>
      <h1 class="display type-title">{{ en(objectType.displayName) ?? objectType.typeId }}<span class="dot"></span></h1>
      <p v-if="objectType.description" class="type-desc">{{ en(objectType.description) }}</p>
      <dl class="type-facts">
        <div class="fact-row">
          <dt>Active listings</dt>
          <dd>{{ activeCount.toLocaleString('sv-SE') }}</dd>
        </div>
        <div v-if="priceRange" class="fact-row">
          <dt>Price range</dt>
          <dd>{{ priceRange }}</dd>
        </div>
        <div v-if="sizeRange" class="fact-row">
          <dt>Size</dt>
          <dd>{{ sizeRange }}</dd>
        </div>
      </dl>
    </div>
  </header>
</template>

<style scoped>
.type-header {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 24px;
  align-items: start;
  padding-top: 24px;
}

.type-icon {
  font-size: 56px;
  line-height: 1;
  padding-top: 8px;
}

.type-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.type-title {
  font-size: clamp(36px, 8vw, 80px);
  line-height: 0.92;
  margin: 8px 0 0;
}

.type-desc {
  max-width: 680px;
  font-size: 15px;
  line-height: 1.6;
  color: var(--ink-soft);
  margin: 0;
}

.type-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 0 32px;
  margin: 0;
  padding: 16px 0;
  border-top: 1px solid var(--line);
}

.fact-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 120px;
}

.fact-row dt {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--muted);
}

.fact-row dd {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
}

@media (max-width: 600px) {
  .type-header {
    grid-template-columns: minmax(0, 1fr);
  }
  .type-icon {
    font-size: 40px;
    padding-top: 0;
  }
}
</style>
