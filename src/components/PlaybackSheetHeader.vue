<script setup lang="ts">
import { ChevronDown, Play, Pause } from "lucide-vue-next";
import { current, state, toggle } from "../services/player";
defineEmits(["close"]);
</script>
<template>
  <div class="sheet-head" v-if="current">
    <div class="compact-track">
      <img v-if="current.cover" :src="current.cover" alt="" /><i
        v-else
        class="cover"
        >{{ current.title[0] }}</i
      >
      <div class="track-caption">
        <strong>{{ current.title }}</strong
        ><span>{{ current.artist }}</span>
      </div>
      <button
        :aria-label="state.playing ? 'Pausar' : 'Reproducir'"
        @click="toggle"
      >
        <component :is="state.playing ? Pause : Play" fill="currentColor" />
      </button>
    </div>
    <div class="head-progress">
      <i
        :style="{
          width:
            Math.min(100, (100 * state.pos) / (current.duration || 1)) + '%',
        }"
      />
    </div>
    <button
      class="close-panel"
      aria-label="Volver al reproductor"
      @click="$emit('close')"
    >
      <ChevronDown />
    </button>
  </div>
</template>
