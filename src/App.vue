<script setup lang="ts">
import { Capacitor } from "@capacitor/core";
import MiniPlayer from "./components/MiniPlayer.vue";
import FeaturedTrack from "./components/FeaturedTrack.vue";
import TrackRow from "./components/TrackRow.vue";
import { fetchLyrics } from "./services/lyrics";
import { dominantColor } from "./services/artwork";
import { validateBackup, matchTrack, applyTrack } from "./services/backup";
import { ref, computed, watch, onMounted, nextTick } from "vue";
import {
  Search,
  SlidersHorizontal,
  Settings2,
  FolderPlus,
  Music2,
  ListMusic,
  Disc3,
  Mic2,
  Folder,
  Play,
  Pause,
  Shuffle,
  Download,
  Heart,
  Ellipsis,
  SkipBack,
  SkipForward,
  Repeat,
  ChevronDown,
  ChevronLeft,
  X,
  Clock3,
  ListOrdered,
  Plus,
  Check,
  ArrowUp,
  ArrowDown,
  AlignLeft,
} from "lucide-vue-next";
import {
  demos,
  native,
  bridge,
  db,
  files,
  readTrack,
  dataUrl,
  deliver,
  audioBlob,
} from "./services/library";
import {
  tracks,
  lists,
  settings,
  state,
  current,
  message,
  tell,
  init,
  start,
  play,
  pause,
  toggle,
  step,
  seek,
  shuffle,
  speed,
  sleep,
  equalize,
  syncQueue,
} from "./services/player";
import { clock, exportText, visible, parseLyrics } from "./domain/library";
const tabs = ["Canciones", "Playlists", "Álbumes", "Artistas", "Carpetas"],
  icons = [Music2, ListMusic, Disc3, Mic2, Folder];
const sorts = [
  "Más recientes",
  "Más reproducido",
  "A a Z",
  "Artista",
  "Álbum",
  "Duración más larga",
];
const smart = ["Favoritas", "Top 25 Más Escuchadas", "Recién Agregadas"];
const menu = [
  "Editar información",
  "Agregar a playlist",
  "Compartir archivo",
  "Velocidad de reproducción",
  "Temporizador para dormir",
  "Ocultar de la biblioteca",
  "Eliminar del dispositivo",
];
const presets = {
  Plano: [0, 0, 0, 0, 0],
  "Vallenato / Bajos": [5, 3, 0, 2, 1],
  "Urbano / Reggaetón": [6, 2, -1, 1, 3],
  Vocal: [-2, 0, 4, 3, 0],
  Acústico: [2, 1, 0, 2, 3],
};
const tab = ref("Canciones"),
  group = ref(""),
  query = ref(""),
  searching = ref(false),
  sheet = ref(""),
  target = ref<any>(),
  full = ref(false),
  lyrics = ref(false),
  folderInput = ref(),
  backupInput = ref(),
  name = ref(""),
  edit = ref<any>({}),
  manual = ref(""),
  scanning = ref(false),
  feature = ref(0),
  searchInput = ref(),
  loaded = ref(false);
const pending = ref<any[]>([]);
const lib = computed(() => visible(tracks, settings.short));
const featured = computed(
  () => lib.value[feature.value % Math.max(lib.value.length, 1)],
);
function openTab(v) {
  tab.value = v;
  group.value = "";
  folderPath.value = "";
}
function matches(t) {
  return [t.title, t.artist, t.album]
    .join(" ")
    .toLocaleLowerCase()
    .includes(query.value.trim().toLocaleLowerCase());
}
function groupLabel(g) {
  return typeof g === "string" ? g.split("\u001f")[0] : g;
}
function albumKey(t) {
  return t.album + "\u001f" + (t.albumArtist || t.artist);
}
function folderName(t) {
  return (t.folder || "Audio").replace(/^\/+|\/+$/g, "");
}
const folderPath = ref("");
const childFolders = computed(() => {
  const prefix = folderPath.value ? folderPath.value + "/" : "";
  return [
    ...new Set(
      lib.value
        .filter(matches)
        .map(folderName)
        .filter((p) => p.startsWith(prefix) && p !== folderPath.value)
        .map((p) => prefix + p.slice(prefix.length).split("/")[0]),
    ),
  ].sort();
});
function enterGroup(g) {
  if (tab.value === "Carpetas") folderPath.value = g;
  else group.value = g;
}
function backGroup() {
  if (tab.value === "Carpetas")
    folderPath.value = folderPath.value.split("/").slice(0, -1).join("/");
  else group.value = "";
}
const groups = computed(() => {
  if (tab.value === "Playlists") return [...smart, ...lists.map((l) => l.name)];
  if (tab.value === "Carpetas") return childFolders.value;
  return [
    ...new Set(
      lib.value
        .filter(matches)
        .map((t) => (tab.value === "Álbumes" ? albumKey(t) : t[field()])),
    ),
  ].sort();
});
function field() {
  return (
    { Álbumes: "album", Artistas: "artist", Carpetas: "folder" }[tab.value] ||
    "title"
  );
}
function members(g) {
  let rows = lib.value;
  if (tab.value === "Playlists") {
    if (g === smart[0]) return rows.filter((t) => t.favorite);
    if (g === smart[1])
      return rows
        .filter((t) => t.plays)
        .sort((a, b) => b.plays - a.plays)
        .slice(0, 25);
    if (g === smart[2]) return [...rows].sort((a, b) => b.added - a.added);
    return (lists.find((l) => l.name === g)?.ids || [])
      .map((id) => rows.find((t) => t.id === id))
      .filter(Boolean);
  }
  if (tab.value === "Carpetas")
    return rows.filter(
      (t) => folderName(t) === g || folderName(t).startsWith(g + "/"),
    );
  return rows.filter(
    (t) => (tab.value === "Álbumes" ? albumKey(t) : t[field()]) === g,
  );
}
const rows = computed(() => {
  let r = (
    tab.value === "Carpetas"
      ? lib.value.filter((t) => folderName(t) === folderPath.value)
      : group.value
        ? members(group.value)
        : lib.value
  ).filter(matches);
  if (group.value && tab.value === "Playlists") return r;
  return r.sort((a, b) => {
    switch (settings.sort) {
      case sorts[0]:
        return (b.modified || b.added) - (a.modified || a.added);
      case sorts[1]:
        return b.plays - a.plays;
      case sorts[5]:
        return b.duration - a.duration;
      default:
        const k =
          { Artista: "artist", Álbum: "album" }[settings.sort] || "title";
        return a[k].localeCompare(b[k], "es");
    }
  });
});
const rowView = computed(
  () =>
    tab.value === "Canciones" ||
    !!group.value ||
    (tab.value === "Carpetas" && !!folderPath.value),
);
function favorite(t) {
  t.favorite = !t.favorite;
  if (native)
    import("@capacitor/haptics").then((m) => m.Haptics.selectionChanged());
}
function select(t) {
  target.value = t;
  sheet.value = "Opciones";
}
function scan() {
  if (native) importNative();
  else folderInput.value.click();
}
function merge(t, indexed?: Map<string, any>) {
  const old = indexed ? indexed.get(t.id) : tracks.find((x) => x.id === t.id);
  if (old) {
    const { added, plays, ...metadata } = t;
    if (old.manualLyric) delete metadata.lyric;
    Object.assign(old, metadata, old.edits);
  } else {
    tracks.push(t);
    indexed?.set(t.id, t);
  }
  const linked = pending.value.filter(
    (s) => matchTrack(tracks, s)?.id === t.id,
  );
  if (linked.length === 1) {
    const s = linked[0];
    applyTrack(
      tracks.find((x) => x.id === t.id),
      s,
    );
    lists.forEach(
      (l) => (l.ids = l.ids.map((id) => (id === s.id ? t.id : id))),
    );
    pending.value = pending.value.filter((x) => x !== s);
    db.setItem("pending", JSON.parse(JSON.stringify(pending.value)));
  }
}
async function importNative(pick = false) {
  if (scanning.value) return;
  scanning.value = true;
  try {
    let page = pick ? await bridge.folder() : await bridge.scan();
    const items = [];
    while (true) {
      for (const track of page.items) {
        track.cover = track.coverFile
          ? Capacitor.convertFileSrc(track.coverFile)
          : "";
        items.push(track);
      }
      if (!page.next) break;
      page = await bridge.scanPage({ next: page.next });
    }
    const indexed = new Map(tracks.map((t) => [t.id, t]));
    items.forEach((t) => merge({ ...t, available: true }, indexed));
    if (!pick) {
      const found = new Set(items.map((t) => t.id));
      tracks
        .filter(
          (t) =>
            t.id.startsWith("content://media/external/audio/media/") &&
            !found.has(t.id),
        )
        .forEach((t) => (t.available = false));
    }
    tell(items.length + " archivos encontrados");
  } catch (e) {
    tell(e.message);
  } finally {
    scanning.value = false;
  }
}
async function importWeb(e) {
  const selected = Array.from(e.target.files) as File[];
  scanning.value = true;
  let n = 0;
  try {
    const sidecars = new Map(
      selected
        .filter((f) => /\.lrc$/i.test(f.name))
        .map((f) => [f.webkitRelativePath.replace(/\.lrc$/i, ""), f]),
    );
    for (const f of selected.filter((f) =>
      /\.(mp3|m4a|flac|ogg|wav)$/i.test(f.name),
    )) {
      const existing = tracks.find(
        (x) => x.id === "web:" + (f.webkitRelativePath || f.name),
      );
      const t: any =
        existing &&
        existing.modified === f.lastModified &&
        existing.size === f.size
          ? { ...existing }
          : await readTrack(f);
      const lrc = sidecars.get(f.webkitRelativePath.replace(/\.[^.]+$/, ""));
      if (lrc && !tracks.find((x) => x.id === t.id)?.manualLyric)
        t.lyric = await lrc.text();
      merge(t);
      n++;
    }
    const roots = new Set(
      selected.map((f) => f.webkitRelativePath.split("/")[0]),
    );
    const seen = new Set(selected.map((f) => "web:" + f.webkitRelativePath));
    tracks
      .filter(
        (t) =>
          t.id.startsWith("web:") && roots.has(t.id.slice(4).split("/")[0]),
      )
      .forEach((t) => (t.available = seen.has(t.id)));
    if (n && tracks.some((t) => t.demo)) {
      pause();
      tracks.splice(0, tracks.length, ...tracks.filter((t) => !t.demo));
      state.queue = tracks.map((t) => t.id);
      state.index = 0;
      state.pos = 0;
    }
    tell(n + " canciones importadas");
  } catch (e) {
    tell(e.message);
  } finally {
    scanning.value = false;
    e.target.value = "";
  }
}
async function txt() {
  await deliver(
    (group.value || "Canciones") + ".txt",
    new Blob([exportText(rows.value)], { type: "text/plain;charset=utf-8" }),
  );
  tell("Lista exportada");
}
function newList() {
  const v = name.value.trim();
  if (!v || [...smart, ...lists.map((l) => l.name)].includes(v))
    return tell("Elige un nombre único");
  lists.push({ name: v, ids: [] });
  name.value = "";
  if (sheet.value === "Nueva playlist") sheet.value = "";
  else if (sheet.value === menu[1])
    lists[lists.length - 1].ids.push(target.value.id);
}
async function action(a) {
  const t = target.value;
  if (a === menu[2]) {
    try {
      if (native) {
        const { uri } = await bridge.shareFile({ id: t.id, name: t.name });
        const { Share } = await import("@capacitor/share");
        await Share.share({ files: [uri] });
      } else {
        const b = await audioBlob(t);
        if (!b) throw Error("Archivo no disponible");
        const f = new File([b], t.name || t.title + ".wav", { type: b.type });
        if (navigator.canShare?.({ files: [f] }))
          await navigator.share({ files: [f] });
        else await deliver(f.name, f);
      }
    } catch (e) {
      tell(e.message);
    }
    sheet.value = "";
    return;
  }
  if (a === menu[5]) {
    t.hidden = true;
    sheet.value = "";
    return;
  }
  edit.value = {
    title: t.title,
    artist: t.artist,
    album: t.album,
    cover: t.cover,
  };
  sheet.value = a;
}
async function remove() {
  const t = target.value;
  try {
    if (native) await bridge.remove({ id: t.id });
    else await files.removeItem(t.id);
    const active = current.value?.id;
    if (active === t.id) pause();
    tracks.splice(tracks.indexOf(t), 1);
    lists.forEach((l) => (l.ids = l.ids.filter((id) => id !== t.id)));
    state.queue = state.queue.filter((id) => id !== t.id);
    state.index = Math.max(0, state.queue.indexOf(active));
    syncQueue();
    sheet.value = "";
  } catch (e) {
    tell(e.message);
  }
}
async function backup() {
  await deliver(
    "Sonora.json",
    new Blob(
      [
        JSON.stringify({
          version: 1,
          lists,
          settings,
          tracks: tracks
            .map(
              ({
                id,
                title,
                artist,
                album,
                name,
                duration,
                favorite,
                hidden,
                plays,
                lyric,
                offset,
                edits,
              }) => ({
                id,
                title,
                artist,
                album,
                name,
                duration,
                favorite,
                hidden,
                plays,
                lyric,
                offset,
                edits,
              }),
            )
            .concat(pending.value),
        }),
      ],
      { type: "application/json" },
    ),
  );
}
async function restore(e) {
  try {
    const b = validateBackup(JSON.parse(await e.target.files[0].text()));
    const ids = new Map();
    const missing = [];
    for (const s of b.tracks) {
      const t = matchTrack(tracks, s);
      if (t) {
        ids.set(s.id, t.id);
        applyTrack(t, s);
      } else missing.push(s);
    }
    pending.value = missing;
    await db.setItem("pending", missing);
    lists.splice(
      0,
      lists.length,
      ...b.lists.map((l) => ({
        ...l,
        ids: l.ids.map((id) => ids.get(id) || id),
      })),
    );
    Object.assign(settings, b.settings);
    equalize();
    tell(
      "Respaldo importado" +
        (missing.length ? " · " + missing.length + " pistas por vincular" : ""),
    );
  } catch {
    tell("El respaldo no es válido");
  }
  e.target.value = "";
}
watch(
  () => current.value?.id,
  () => fetchLyrics(current.value),
);
const lines = computed(() => parseLyrics(current.value?.lyric)),
  lineIndex = computed(() =>
    lines.value.findLastIndex(
      (l) => l.time <= state.pos - (current.value?.offset || 0),
    ),
  );
watch(lineIndex, () =>
  nextTick(() =>
    document
      .querySelector(".line.active")
      ?.scrollIntoView({ block: "center", behavior: "smooth" }),
  ),
);
let touch = [0, 0];
function swipe(e, mode) {
  const dx = e.changedTouches[0].clientX - touch[0],
    dy = e.changedTouches[0].clientY - touch[1];
  if (mode === "mini" && dy < -45) full.value = true;
  if (mode === "full") {
    if (dy > 60) full.value = false;
    else if (Math.abs(dx) > 55) step(dx < 0 ? 1 : -1);
  }
}
function touchStart(e) {
  touch = [e.touches[0].clientX, e.touches[0].clientY];
}
function queueEdit(i, delta) {
  const id = current.value?.id;
  if (delta === 0) {
    if (state.queue.length === 1 || state.queue[i] === id)
      return tell("La pista está en reproducción");
    state.queue.splice(i, 1);
  } else if (i + delta >= 0 && i + delta < state.queue.length) {
    const [v] = state.queue.splice(i, 1);
    state.queue.splice(i + delta, 0, v);
  }
  state.index = state.queue.indexOf(id);
  syncQueue();
}
function cycleRepeat() {
  state.repeat = (state.repeat + 1) % 3;
  syncQueue();
  tell(["Repetición apagada", "Repetir todo", "Repetir una"][state.repeat]);
}
const tone = ref("#302040");
watch(
  () => current.value?.cover,
  async (src) => {
    tone.value = "#302040";
    if (src)
      try {
        const color = await dominantColor(src);
        if (current.value?.cover === src) tone.value = color;
      } catch {}
  },
);
onMounted(async () => {
  pending.value = (await db.getItem("pending")) || [];
  await init(demos);
  loaded.value = true;
  if (native && !tracks.length) importNative();
});
</script>
<template>
  <div class="shell">
    <header>
      <div class="wrap top">
        <a class="brand" href="#" @click.prevent="openTab('Canciones')"
          ><i><AudioLines /></i> Sonora</a
        >
        <div class="toptools">
          <button
            class="search"
            @click="
              searching = !searching;
              nextTick(() => searchInput?.focus());
            "
          >
            <Search /><span>Buscar música</span></button
          ><button
            class="round"
            aria-label="Ajustes"
            @click="sheet = 'Ajustes'"
          >
            <Settings2 />
          </button>
        </div>
      </div>
    </header>
    <main class="wrap">
      <div v-if="searching" class="searchbox">
        <Search /><input
          ref="searchInput"
          v-model="query"
          placeholder="Título, artista o álbum"
        /><button
          @click="
            query = '';
            searching = false;
          "
        >
          <X />
        </button>
      </div>
      <div class="page-title">
        <div>
          <small><span class="status"></span> BIBLIOTECA LOCAL</small>
          <h1>Tu biblioteca</h1>
        </div>
        <button class="outline" @click="scan">
          <FolderPlus />{{ scanning ? "Escaneando…" : "Importar música" }}
        </button>
      </div>
      <FeaturedTrack
        :featured="featured"
        :lib="lib"
        :feature="feature"
        @play="start(lib, featured)"
        @select="feature = $event"
      />
      <nav>
        <button
          v-for="(v, i) in tabs"
          :class="{ active: v === tab }"
          @click="openTab(v)"
        >
          <component :is="icons[i]" />{{ v }}
        </button>
      </nav>
      <div class="section-head">
        <div>
          <button v-if="group || folderPath" @click="backGroup">
            <ChevronLeft />
          </button>
          <h2>{{ groupLabel(group) || folderPath || tab }}</h2>
          <span class="count">{{ rowView ? rows.length : groups.length }}</span>
        </div>
        <button
          v-if="rowView"
          class="quiet"
          @click="sheet = 'Ordenar canciones por'"
        >
          <SlidersHorizontal /> Ordenar
        </button>
      </div>
      <div class="actions" v-if="rowView">
        <button class="primary" @click="start(rows)">
          <Play fill="currentColor" />Reproducir todo</button
        ><button class="outline" @click="start(rows, null, true)">
          <Shuffle />Aleatorio</button
        ><button class="outline export" @click="txt">
          <Download />Exportar .txt
        </button>
      </div>
      <div v-if="tab === 'Carpetas' && rowView" class="folderlinks">
        <button v-for="g in groups" class="outline" @click="enterGroup(g)">
          <Folder />{{ g.split("/").pop() }}
        </button>
      </div>
      <div v-if="rowView" class="table">
        <div class="tr th">
          <span>#</span><span>CANCIÓN</span><span class="albumcol">ÁLBUM</span
          ><Clock3 /><span></span>
        </div>
        <TrackRow
          v-for="(t, i) in rows"
          :key="t.id"
          :t="t"
          :i="Number(i)"
          @play="start(rows, t)"
          @favorite="favorite(t)"
          @options="select(t)"
        />
        <p v-if="!rows.length && loaded" class="empty">
          No hay canciones en esta vista.
        </p>
      </div>
      <template v-else
        ><button
          v-if="tab === 'Playlists'"
          class="outline"
          @click="sheet = 'Nueva playlist'"
        >
          <Plus />Nueva playlist
        </button>
        <div class="groups">
          <article v-for="g in groups">
            <button @click="enterGroup(g)">
              <i
                class="groupart"
                :style="{
                  backgroundImage: members(g)[0]?.cover
                    ? 'url(' + members(g)[0].cover + ')'
                    : '',
                }"
                ><span
                  v-if="tab === 'Playlists' && members(g).length > 1"
                  class="collage"
                  ><i
                    v-for="t in members(g).slice(0, 4)"
                    :style="{ backgroundImage: 'url(' + t.cover + ')' }"
                  ></i></span
                ><component v-else :is="icons[tabs.indexOf(tab)]" /></i
              ><strong>{{ groupLabel(g) }}</strong
              ><label v-if="tab === 'Álbumes'">{{ g.split("\u001f")[1] }}</label
              ><label>{{ members(g).length }} canciones</label></button
            ><button
              aria-label="Reproducir colección"
              @click="start(members(g))"
            >
              <Play />
            </button>
          </article></div
      ></template>
    </main>
    <MiniPlayer @expand="full = true" @repeat="cycleRepeat" />
    <section
      v-if="full && current"
      class="overlay player"
      :style="{ '--tone': tone }"
    >
      <div class="playerbox">
        <div class="between">
          <button aria-label="Minimizar" @click="full = false">
            <ChevronDown /></button
          ><small>REPRODUCCIÓN ACTUAL</small
          ><button @click="select(current)"><Ellipsis /></button>
        </div>
        <div
          v-if="!lyrics"
          class="bigart"
          :style="{ backgroundImage: 'url(' + current.cover + ')' }"
          @touchstart="touchStart"
          @touchend="swipe($event, 'full')"
        ></div>
        <div v-else class="lyricbox">
          <template v-if="lines.length"
            ><p
              v-for="(l, i) in lines"
              class="line"
              :class="{ active: i === lineIndex }"
            >
              {{ l.text }}
            </p></template
          >
          <p v-else>
            {{
              current.lyric ||
              (current.instrumental ? "Instrumental" : "Sin letra guardada")
            }}
          </p>
        </div>
        <div class="between">
          <div>
            <h2>{{ current.title }}</h2>
            <label>{{ current.artist }} · {{ current.album }}</label>
          </div>
          <button @click="favorite(current)">
            <Heart :fill="current.favorite ? 'currentColor' : 'none'" />
          </button>
        </div>
        <input
          type="range"
          aria-label="Posición"
          :max="current.duration"
          :value="state.pos"
          step=".1"
          @input="seek(($event.target as HTMLInputElement).value)"
        />
        <div class="between">
          <label>{{ clock(state.pos) }}</label
          ><label>{{ clock(current.duration) }}</label>
        </div>
        <div class="controls">
          <button :class="{ violet: state.shuffle }" @click="shuffle">
            <Shuffle /></button
          ><button @click="step(-1)"><SkipBack /></button
          ><button class="circleplay" @click="toggle">
            <component :is="state.playing ? Pause : Play" /></button
          ><button @click="step(1)"><SkipForward /></button
          ><button :class="{ violet: state.repeat }" @click="cycleRepeat">
            <Repeat />
          </button>
        </div>
        <div class="between">
          <button @click="sheet = 'Ecualizador'"><SlidersHorizontal /></button
          ><button @click="lyrics = !lyrics"><AlignLeft /> Letras</button
          ><button @click="sheet = 'A continuación'"><ListOrdered /></button>
        </div>
        <div v-if="lyrics" class="actions">
          <button
            v-for="d in [-0.5, 0.5]"
            @click="current.offset = (current.offset || 0) + d"
          >
            {{ d > 0 ? "+" : "" }}{{ d }}s</button
          ><button
            @click="
              manual = current.lyric || '';
              sheet = 'Editar letra';
            "
          >
            Editar / Pegar letra manual
          </button>
        </div>
      </div>
    </section>
    <div v-if="sheet" class="backdrop" @click.self="sheet = ''">
      <section class="sheet" role="dialog" :aria-label="sheet">
        <div class="between">
          <h2>{{ sheet }}</h2>
          <button aria-label="Cerrar" @click="sheet = ''"><X /></button>
        </div>
        <template v-if="sheet === 'Ajustes'"
          ><button @click="scan"><FolderPlus />Re-escanear biblioteca</button
          ><button v-if="native" @click="importNative(true)">
            <Folder />Elegir carpeta con archivos de letra</button
          ><label
            ><input type="checkbox" v-model="settings.short" /> Ocultar audios
            cortos (&lt; 45 segundos)</label
          ><label
            >Crossfade suave
            <select
              v-model.number="settings.fade"
              @change="
                native &&
                bridge.control({ action: 'fade', value: settings.fade })
              "
            >
              <option v-for="s in [0, 3, 5]" :value="s">{{ s }} s</option>
            </select></label
          ><button @click="sheet = 'Canciones ocultas'">
            Canciones ocultas</button
          ><button @click="backup">Exportar respaldo JSON</button
          ><button @click="backupInput.click()">
            Importar respaldo JSON
          </button></template
        >
        <template v-if="sheet === 'Canciones ocultas'"
          ><button
            v-for="t in tracks.filter((t) => t.hidden)"
            @click="t.hidden = false"
          >
            {{ t.title }} · Mostrar
          </button>
          <p v-if="!tracks.some((t) => t.hidden)">
            No hay canciones ocultas.
          </p></template
        >
        <template v-if="sheet === 'Ordenar canciones por'"
          ><button
            v-for="s in sorts"
            @click="
              settings.sort = s;
              sheet = '';
            "
          >
            {{ s }} <Check v-if="s === settings.sort" /></button
        ></template>
        <template v-if="sheet === 'Opciones'"
          ><label>{{ target.title }}</label
          ><button v-for="a in menu" @click="action(a)">
            {{ a }}
          </button></template
        >
        <template v-if="sheet === menu[0]"
          ><label
            v-for="(v, k) in {
              title: 'Título',
              artist: 'Artista',
              album: 'Álbum',
            }"
            >{{ v }}<input v-model="edit[k]" /></label
          ><label
            >Carátula<input
              type="file"
              accept="image/*"
              @change="
                async (e) => {
                  if ((e.target as HTMLInputElement).files[0])
                    edit.cover = await dataUrl(
                      (e.target as HTMLInputElement).files[0],
                    );
                }
              " /></label
          ><button
            class="primary"
            @click="
              Object.assign(target, edit, { edits: { ...edit } });
              sheet = '';
            "
          >
            Guardar
          </button></template
        >
        <template v-if="sheet === menu[1]"
          ><label v-for="l in lists"
            ><input
              type="checkbox"
              :checked="l.ids.includes(target.id)"
              @change="
                l.ids = l.ids.includes(target.id)
                  ? l.ids.filter((i) => i !== target.id)
                  : [...l.ids, target.id]
              "
            />
            {{ l.name }}</label
          ></template
        >
        <form
          v-if="sheet === 'Nueva playlist' || sheet === menu[1]"
          @submit.prevent="newList"
        >
          <input
            v-model="name"
            required
            placeholder="Nombre de la playlist"
          /><button class="primary">Crear playlist</button>
        </form>
        <template v-if="sheet === menu[3]"
          ><button
            v-for="v in [0.75, 1, 1.25, 1.5]"
            @click="
              speed(v);
              sheet = '';
            "
          >
            {{ v }}x <Check v-if="state.rate === v" /></button
        ></template>
        <template v-if="sheet === menu[4]"
          ><button
            v-for="v in [
              'Apagado',
              '15 min',
              '30 min',
              '45 min',
              '60 min',
              'Al terminar esta canción',
            ]"
            @click="
              sleep(v);
              sheet = '';
            "
          >
            {{ v }} <Check v-if="state.sleep === v" /></button
        ></template>
        <template v-if="sheet === menu[6]"
          ><p>
            {{
              native
                ? "Se eliminará el archivo del dispositivo."
                : "Se eliminará la copia importada en este navegador."
            }}
            ¿Eliminar «{{ target.title }}»?
          </p>
          <button @click="remove">Confirmar eliminación</button></template
        >
        <template v-if="sheet === 'Editar letra'">
          <textarea v-model="manual" rows="10"></textarea
          ><button
            @click="
              current.lyric = manual;
              current.manualLyric = true;
              sheet = '';
            "
          >
            Guardar letra
          </button></template
        >
        <template v-if="sheet === 'Ecualizador'"
          ><select
            @change="
              settings.bands = [
                ...presets[($event.target as HTMLInputElement).value],
              ];
              equalize();
            "
          >
            <option v-for="(_, k) in presets">{{ k }}</option></select
          ><label
            v-for="(hz, i) in [
              '60 Hz',
              '230 Hz',
              '910 Hz',
              '3.6 kHz',
              '14 kHz',
            ]"
            >{{ hz }} · {{ settings.bands[i] }} dB<input
              type="range"
              min="-12"
              max="12"
              v-model.number="settings.bands[i]"
              @input="equalize" /></label
        ></template>
        <template v-if="sheet === 'A continuación'"
          ><div class="between" v-for="(id, i) in state.queue">
            <button @click="play(i)">
              {{ tracks.find((t) => t.id === id)?.title }}
            </button>
            <div>
              <button @click="queueEdit(i, -1)"><ArrowUp /></button
              ><button @click="queueEdit(i, 1)"><ArrowDown /></button
              ><button @click="queueEdit(i, 0)"><X /></button>
            </div></div
        ></template>
      </section>
    </div>
    <div v-if="message.text" role="status" class="toast">
      {{ message.text }}
    </div>
    <input
      hidden
      ref="folderInput"
      type="file"
      webkitdirectory
      multiple
      accept="audio/*,.lrc"
      @change="importWeb"
    /><input
      hidden
      ref="backupInput"
      type="file"
      accept="application/json"
      @change="restore"
    />
  </div>
</template>
