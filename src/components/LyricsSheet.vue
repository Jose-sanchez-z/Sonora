<script setup lang="ts">
import { ref, watch, nextTick, onMounted } from "vue";
import {
  MessageSquareQuote,
  Plus,
  Search,
  Pencil,
  LoaderCircle,
} from "lucide-vue-next";
import PlaybackSheetHeader from "./PlaybackSheetHeader.vue";
import { current, seek } from "../services/player";
import { fetchLyrics } from "../services/lyrics";
const props = defineProps<{
  lines: { text: string; time: number }[];
  active: number;
}>();
defineEmits(["close", "edit", "search"]);
const body = ref<HTMLElement>(),
  busy = ref(false),
  notice = ref("");
async function center() {
  await nextTick();
  body.value?.querySelector('[aria-current="true"]')?.scrollIntoView({
    block: "center",
    behavior: matchMedia("(prefers-reduced-motion: reduce)").matches
      ? "instant"
      : "smooth",
  });
}
onMounted(center);
watch(() => [props.active, current.value?.id], center);
watch(
  () => current.value?.id,
  () => {
    notice.value = "";
    busy.value = false;
  },
);
async function lookup() {
  const t = current.value;
  busy.value = true;
  notice.value = "";
  const result = await fetchLyrics(t, true);
  if (t === current.value) {
    busy.value = false;
    notice.value = result || "";
  }
}
function jump(time: number) {
  seek(
    Math.max(
      0,
      Math.min(current.value.duration, time + (current.value.offset || 0)),
    ),
  );
}
</script>
<template>
  <section
    class="detail-panel"
    role="dialog"
    aria-modal="true"
    aria-label="Letras"
  >
    <div class="detail-inner">
      <PlaybackSheetHeader @close="$emit('close')" />
      <template v-if="current.lyric"
        ><div ref="body" class="verses scroll-area">
          <button
            v-for="(l, i) in lines"
            :key="i"
            :aria-current="i === active"
            @click="jump(l.time)"
          >
            {{ l.text || "♪" }}
          </button>
          <p v-if="!lines.length">{{ current.lyric }}</p>
        </div>
        <div class="sheet-actions">
          <template v-if="lines.length"
            ><button
              v-for="d in [-0.5, 0.5]"
              @click="current.offset = (current.offset || 0) + d"
            >
              {{ d > 0 ? "+" : "−" }}0.5s</button
            ><output>{{ (current.offset || 0).toFixed(1) }} s</output></template
          ><button aria-label="Editar letra" @click="$emit('edit')">
            <Pencil />
          </button></div
      ></template>
      <template v-else
        ><div class="no-lyrics">
          <MessageSquareQuote />
          <h2>Sin letras</h2>
          <p role="status">{{ notice }}</p>
          <button class="manual-search" @click="$emit('search')">
            Editar búsqueda
          </button>
        </div>
        <div class="sheet-actions lyric-tools">
          <button aria-label="Agregar letra manualmente" @click="$emit('edit')">
            <Plus /></button
          ><button
            aria-label="Buscar letra en LRCLIB"
            :disabled="busy"
            @click="lookup"
          >
            <component :is="busy ? LoaderCircle : Search" />
          </button></div
      ></template>
    </div>
  </section>
</template>
