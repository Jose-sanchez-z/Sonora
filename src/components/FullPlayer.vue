<script setup lang="ts">
import { computed } from "vue";
import {
  ChevronLeft,
  MoreVertical,
  Check,
  Plus,
  Shuffle,
  Timer,
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Expand,
  Share2,
  ListMusic,
} from "lucide-vue-next";
import {
  state,
  current,
  tracks,
  toggle,
  seek,
  step,
  shuffle,
} from "../services/player";
import { clock } from "../domain/library";
import LyricsPreview from "./LyricsPreview.vue";
defineProps<{ line: string }>();
const emit = defineEmits([
  "close",
  "menu",
  "favorite",
  "sleep",
  "artwork",
  "share",
  "queue",
  "lyrics",
]);
const upcoming = computed(() => {
  if (state.sleep === "Al terminar esta canción") return;
  const i = state.repeat === 2 ? state.index : state.index + 1;
  return tracks.find(
    (t) =>
      t.id ===
      state.queue[i === state.queue.length && state.repeat === 1 ? 0 : i],
  );
});
let point = [0, 0];
function swipe(e: TouchEvent) {
  const dx = e.changedTouches[0].clientX - point[0],
    dy = e.changedTouches[0].clientY - point[1];
  if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy)) step(dx < 0 ? 1 : -1);
  else if (dy > 65 && dy > Math.abs(dx)) emit("close");
}
</script>
<template>
  <section
    class="now-screen"
    role="dialog"
    aria-label="Reproductor"
    aria-modal="true"
  >
    <div class="now-inner">
      <div class="player-heading">
        <button aria-label="Minimizar reproductor" @click="emit('close')">
          <ChevronLeft />
        </button>
        <div>
          <small>Reproduciendo desde…</small><strong>{{ state.origin }}</strong>
        </div>
        <button aria-label="Opciones de canción" @click="emit('menu')">
          <MoreVertical />
        </button>
      </div>
      <div
        class="sleeve"
        @touchstart="
          point = [$event.touches[0].clientX, $event.touches[0].clientY]
        "
        @touchend="swipe"
      >
        <img
          v-if="current.cover"
          :src="current.cover"
          :alt="current.album"
        /><strong v-else>{{ current.title.slice(0, 2).toUpperCase() }}</strong>
      </div>
      <p class="next-up" v-if="upcoming">
        Siguiente canción: <span>{{ upcoming.title }}</span>
      </p>
      <div class="now-meta">
        <div>
          <h2>{{ current.title }}</h2>
          <p>{{ current.artist }}</p>
        </div>
        <button
          aria-label="Favorito"
          :aria-pressed="!!current.favorite"
          @click="emit('favorite')"
        >
          <component :is="current.favorite ? Check : Plus" />
        </button>
      </div>
      <div class="position">
        <input
          type="range"
          aria-label="Posición"
          min="0"
          :max="current.duration"
          step=".1"
          :value="state.pos"
          :style="{
            '--played': (100 * state.pos) / (current.duration || 1) + '%',
          }"
          @input="seek(($event.target as HTMLInputElement).value)"
        />
        <div>
          <span>{{ clock(state.pos) }}</span
          ><span>{{ clock(current.duration) }}</span>
        </div>
      </div>
      <div class="now-controls">
        <button
          aria-label="Aleatorio"
          :aria-pressed="state.shuffle"
          @click="shuffle"
        >
          <Shuffle /></button
        ><button aria-label="Anterior" @click="step(-1)">
          <SkipBack fill="currentColor" /></button
        ><button
          class="main-toggle"
          :aria-label="state.playing ? 'Pausar' : 'Reproducir'"
          @click="toggle"
        >
          <component
            :is="state.playing ? Pause : Play"
            fill="currentColor"
          /></button
        ><button aria-label="Siguiente" @click="step(1)">
          <SkipForward fill="currentColor" /></button
        ><button
          aria-label="Temporizador"
          :aria-pressed="state.sleep !== 'Apagado'"
          @click="emit('sleep')"
        >
          <Timer />
        </button>
      </div>
      <div class="now-actions">
        <button aria-label="Portada ampliada" @click="emit('artwork')">
          <Expand /></button
        ><button aria-label="Compartir archivo" @click="emit('share')">
          <Share2 /></button
        ><button aria-label="Abrir fila" @click="emit('queue')">
          <ListMusic />
        </button>
      </div>
      <LyricsPreview :line="line" @open="emit('lyrics')" />
    </div>
  </section>
</template>
