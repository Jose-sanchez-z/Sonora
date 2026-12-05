<script setup lang="ts">
import { ChevronUp } from "lucide-vue-next";
defineProps<{ line: string }>();
const emit = defineEmits(["open"]);
let start = 0;
</script>
<template>
  <button
    class="lyrics-preview"
    aria-label="Letras"
    @click="emit('open')"
    @touchstart="start = $event.touches[0].clientY"
    @touchend="start - $event.changedTouches[0].clientY > 35 && emit('open')"
  >
    <span
      ><strong>Vista previa de la letra</strong
      ><span v-if="line">{{ line }}</span></span
    ><ChevronUp />
  </button>
</template>
