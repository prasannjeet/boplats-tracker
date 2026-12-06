<script setup lang="ts">
import { ref, watch } from 'vue';

// A listing photo that degrades to a neutral placeholder when there is no URL
// or the image fails to load (upstream stops serving images of ended listings,
// and some stored URLs are malformed). Use it for every listing image.
// Attributes (alt, loading, decoding, ...) go to the <img>; only class reaches
// the placeholder. The placeholder fills its container, so the container must
// have a size (aspect-ratio or explicit dimensions), as all image frames do.
defineOptions({ inheritAttrs: false });

const props = defineProps<{ src: string | null | undefined }>();

const failed = ref(false);
watch(
  () => props.src,
  () => {
    failed.value = false;
  },
);
</script>

<template>
  <img v-if="src && !failed" v-bind="$attrs" :src="src" @error="failed = true" />
  <span v-else :class="['listing-image-fallback', $attrs.class]" aria-hidden="true">
    <svg viewBox="0 0 24 24"><path d="M4 6h16v12H4z" /><path d="m4 16 5-5 4 4 3-3 4 4" /><circle cx="9" cy="10" r="1.5" /></svg>
  </span>
</template>

<style scoped>
.listing-image-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  background: var(--bg-soft);
  color: var(--line-strong);
}

.listing-image-fallback svg {
  width: clamp(20px, 30%, 60px);
  aspect-ratio: 1;
  stroke: currentColor;
  fill: none;
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
