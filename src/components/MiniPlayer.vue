<script setup lang="ts">
import {
  Play,
  Pause,
  Shuffle,
  SkipBack,
  SkipForward,
  Repeat,
  ChevronUp,
} from "lucide-vue-next";
import { clock } from "../domain/library";
import { state, current, shuffle, step, toggle } from "../services/player";
const emit = defineEmits(["expand", "repeat"]);
let y = 0;
</script>
<template>
  <footer
    v-if="current"
    @touchstart="y = $event.touches[0].clientY"
    @touchend="$event.changedTouches[0].clientY - y < -45 && emit('expand')"
  >
    <div class="wrap transport">
      <button class="song" @click="emit('expand')">
        <i
          class="cover"
          :style="{ backgroundImage: 'url(' + current.cover + ')' }"
        ></i>
        <div>
          <strong>{{ current.title }}</strong
          ><label>{{ current.artist }}</label>
        </div>
      </button>
      <div class="controls">
        <button
          aria-label="Aleatorio"
          :class="{ violet: state.shuffle }"
          @click="shuffle"
        >
          <Shuffle /></button
        ><button aria-label="Anterior" @click="step(-1)"><SkipBack /></button
        ><button
          class="circleplay"
          aria-label="Reproducir o pausar"
          @click="toggle"
        >
          <component
            :is="state.playing ? Pause : Play"
            fill="currentColor"
          /></button
        ><button aria-label="Siguiente" @click="step(1)"><SkipForward /></button
        ><button
          aria-label="Repetir"
          :class="{ violet: state.repeat }"
          @click="emit('repeat')"
        >
          <Repeat />
        </button>
      </div>
      <button class="quiet" @click="emit('expand')">
        <span>{{ clock(state.pos) }} / {{ clock(current.duration) }}</span
        ><ChevronUp />
      </button>
    </div>
    <div
      class="progress"
      :style="{ width: (100 * state.pos) / current.duration + '%' }"
    ></div>
  </footer>
</template>
