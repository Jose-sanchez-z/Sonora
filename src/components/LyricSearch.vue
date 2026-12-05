<script setup lang="ts">
import { onUnmounted, ref } from "vue";
import { Search } from "lucide-vue-next";
import { searchLyrics, type LyricMatch } from "../services/lyrics";
const props = defineProps<{ track: any }>();
const emit = defineEmits(["saved"]);
const title = ref(props.track.title),
  artist = ref(props.track.artist),
  matches = ref<LyricMatch[]>([]),
  status = ref(""),
  busy = ref(false);
let controller: AbortController;
async function search() {
  controller?.abort();
  controller = new AbortController();
  busy.value = true;
  status.value = "";
  matches.value = [];
  try {
    matches.value = await searchLyrics(
      title.value,
      artist.value,
      controller.signal,
    );
    if (!matches.value.length) status.value = "No se encontraron letras";
  } catch {
    if (!controller.signal.aborted)
      status.value = "No se pudo consultar LRCLIB. Intenta de nuevo.";
  } finally {
    busy.value = false;
  }
}
onUnmounted(() => controller?.abort());
function choose(match: LyricMatch) {
  props.track.lyric = match.syncedLyrics || match.plainLyrics;
  props.track.manualLyric = true;
  props.track.instrumental = false;
  emit("saved");
}
</script>
<template>
  <form class="lyric-search" @submit.prevent="search">
    <label>Título<input v-model.trim="title" required /></label
    ><label>Artista<input v-model.trim="artist" /></label
    ><button class="primary" :disabled="busy">
      <Search />{{ busy ? "Buscando…" : "Buscar en LRCLIB" }}
    </button>
  </form>
  <p v-if="status" role="status">{{ status }}</p>
  <button
    v-for="m in matches"
    :key="m.id"
    class="lyric-match"
    @click="choose(m)"
  >
    <strong>{{ m.trackName }}</strong
    ><span
      >{{ m.artistName }} ·
      {{ m.syncedLyrics ? "Sincronizada" : "Texto" }}</span
    >
  </button>
</template>
