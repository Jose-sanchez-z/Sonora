<script setup lang="ts">
import { computed, ref } from "vue";
import {
  LocateFixed,
  ListX,
  Equal,
  Repeat1,
  Repeat,
  Shuffle,
  Music2,
} from "lucide-vue-next";
import PlaybackSheetHeader from "./PlaybackSheetHeader.vue";
import {
  state,
  tracks,
  play,
  shuffle,
  syncQueue,
  clearQueue,
} from "../services/player";
const emit = defineEmits(["close", "cleared"]);
const scroll = ref<HTMLElement>(),
  dragging = ref(-1);
const indexed = computed(() => new Map(tracks.map((t) => [t.id, t])));
function locate() {
  scroll.value
    ?.querySelector('[aria-current="true"]')
    ?.scrollIntoView({ block: "center", behavior: "smooth" });
}
function move(from: number, to: number) {
  if (from === to || to < 0 || to >= state.queue.length) return;
  const [id] = state.queue.splice(from, 1);
  state.queue.splice(to, 0, id);
  if (state.index === from) state.index = to;
  else if (from < state.index && to >= state.index) state.index--;
  else if (from > state.index && to <= state.index) state.index++;
  if (!state.shuffle) state.original = [...state.queue];
}
function grab(e: PointerEvent, i: number) {
  if (e.button !== 0) return;
  dragging.value = i;
  scroll.value.setPointerCapture(e.pointerId);
}
function drag(e: PointerEvent) {
  if (dragging.value < 0) return;
  const rect = scroll.value.getBoundingClientRect();
  if (e.clientY < rect.top + 38) scroll.value.scrollTop -= 22;
  if (e.clientY > rect.bottom - 38) scroll.value.scrollTop += 22;
  const row = document
    .elementFromPoint(
      e.clientX,
      Math.min(rect.bottom - 1, Math.max(rect.top + 1, e.clientY)),
    )
    ?.closest<HTMLElement>("[data-row]");
  if (row) {
    const to = Number(row.dataset.row);
    move(dragging.value, to);
    dragging.value = to;
  }
}
function release() {
  if (dragging.value >= 0) {
    dragging.value = -1;
    syncQueue();
  }
}
function mode(n: number) {
  if (state.shuffle) shuffle();
  state.repeat = state.repeat === n ? 0 : n;
  syncQueue();
}
function random() {
  state.repeat = 0;
  shuffle();
}
function clear() {
  clearQueue();
  emit("cleared");
}
</script>
<template>
  <section
    class="detail-panel"
    role="dialog"
    aria-modal="true"
    aria-label="Fila"
  >
    <div class="detail-inner">
      <PlaybackSheetHeader @close="$emit('close')" />
      <div class="queue-heading">
        <h2>Fila</h2>
        <button aria-label="Ubicar canción actual" @click="locate">
          <LocateFixed /></button
        ><button aria-label="Limpiar fila" @click="clear"><ListX /></button>
      </div>
      <div
        class="queue-list scroll-area"
        ref="scroll"
        @pointermove="drag"
        @pointerup="release"
        @lostpointercapture="release"
        @pointercancel="release"
      >
        <div
          v-for="(id, i) in state.queue"
          :key="i"
          class="queue-row"
          :class="{ dragging: dragging === i }"
          :data-row="i"
          :aria-current="state.index === i"
        >
          <button class="queued-song" @click="play(i)">
            <span class="queue-cover"
              ><img
                v-if="indexed.get(id)?.cover"
                :src="indexed.get(id).cover"
                loading="lazy"
                alt="" /><Music2 v-else /><span
                v-if="state.playing && state.index === i"
                class="meters"
                ><i /><i /><i /></span
            ></span>
            <div class="track-caption">
              <strong
                >{{ indexed.get(id)?.title }}
                <em v-if="indexed.get(id)?.lyric">LETRAS</em></strong
              ><span
                >{{ indexed.get(id)?.artist }} ·
                {{ indexed.get(id)?.album }}</span
              >
            </div></button
          ><button
            class="handle"
            :aria-label="'Mover ' + indexed.get(id)?.title"
            @pointerdown.prevent="grab($event, i)"
            @keydown.up.prevent="
              move(i, i - 1);
              syncQueue();
            "
            @keydown.down.prevent="
              move(i, i + 1);
              syncQueue();
            "
          >
            <Equal />
          </button>
        </div>
      </div>
      <div class="mode-bar">
        <button
          aria-label="Repetir una canción"
          :aria-pressed="state.repeat === 2"
          @click="mode(2)"
        >
          <Repeat1 />Una</button
        ><button
          aria-label="Repetir toda la fila"
          :aria-pressed="state.repeat === 1"
          @click="mode(1)"
        >
          <Repeat />Todas</button
        ><button :aria-pressed="state.shuffle" @click="random">
          <Shuffle />Aleatorio
        </button>
      </div>
    </div>
  </section>
</template>
