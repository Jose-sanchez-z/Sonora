<script setup lang="ts">
import { Radio, Play } from "lucide-vue-next";
defineProps<{ featured: any; lib: any[]; feature: number }>();
const emit = defineEmits(["play", "select"]);
</script>
<template>
  <section
    v-if="featured"
    class="hero"
    :style="{
      '--art': 'url(' + (featured.cover || '/art/horizonte.webp') + ')',
    }"
  >
    <div class="hero-art"></div>
    <div class="record"><div class="label"></div></div>
    <div class="hero-copy">
      <small><Radio /> EN PORTADA</small>
      <h2>{{ featured.title }}</h2>
      <p>{{ featured.artist }} <b>·</b> {{ featured.album }}</p>
      <button class="hero-btn" @click="emit('play')">
        <Play fill="currentColor" /> Reproducir
      </button>
    </div>
    <div class="dots">
      <button
        v-for="(_, i) in lib.slice(0, 5)"
        :aria-label="'Portada ' + (i + 1)"
        :class="{ active: feature % lib.length === i }"
        @click="emit('select', i)"
      ></button>
    </div>
  </section>
</template>
