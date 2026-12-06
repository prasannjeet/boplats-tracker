<script setup lang="ts">
import { computed } from 'vue';
import { CRITERION_ICONS, FALLBACK_CRITERION_ICON } from '@/lib/criteriaIcons';

// Decorative: the label next to it carries the meaning.
const props = defineProps<{ name: string }>();
const paths = computed(() => CRITERION_ICONS[props.name] ?? FALLBACK_CRITERION_ICON);
</script>

<template>
  <svg class="criterion-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
    <path v-for="(d, i) in paths" :key="i" :d="d" />
  </svg>
</template>

<style scoped>
.criterion-icon {
  width: 1.15em;
  height: 1.15em;
  flex: none;
  stroke: currentColor;
  fill: none;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
