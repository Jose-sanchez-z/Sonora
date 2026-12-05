<script setup lang="ts">
import { ChevronDown } from "lucide-vue-next";
import { current } from "../services/player";
defineEmits(["close"]);
</script>
<template>
  <section
    class="detail-panel art-stage"
    role="dialog"
    aria-label="Portada ampliada"
    aria-modal="true"
  >
    <button aria-label="Volver al reproductor" @click="$emit('close')">
      <ChevronDown /></button
    ><img
      v-if="current.cover"
      :src="current.cover"
      :alt="current.album"
    /><strong v-else>{{ current.title[0] }}</strong>
    <p>{{ current.album }}</p>
  </section>
</template>
