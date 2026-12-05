<script setup lang="ts">
import { activeTheme, selectTheme, themes } from "./services/theme";
import { Capacitor } from "@capacitor/core";
import LyricsSheet from "./components/LyricsSheet.vue";
import QueueSheet from "./components/QueueSheet.vue";
import "./playback.css";
import MiniPlayer from "./components/MiniPlayer.vue";
import FeaturedTrack from "./components/FeaturedTrack.vue";
import TrackRow from "./components/TrackRow.vue";
import { fetchLyrics } from "./services/lyrics";
import LyricSearch from "./components/LyricSearch.vue";
import FullPlayer from "./components/FullPlayer.vue";
import ExpandedArtwork from "./components/ExpandedArtwork.vue";
import { backDestination } from "./domain/navigation";
import { useBackNavigation } from "./composables/useBackNavigation";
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
  Shuffle,
  Download,
  ChevronLeft,
  X,
  Clock3,
  Plus,
  Check,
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
  pause,
  speed,
  sleep,
  equalize,
  syncQueue,
  save,
  remapTrackId,
  removeQueuedTrack,
} from "./services/player";
import { exportText, visible, parseLyrics } from "./domain/library";
import { renamePhysicalFile } from "./services/files";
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
  panel = ref<"" | "lyrics" | "queue" | "artwork">(""),
  folderInput = ref(),
  backupInput = ref(),
  name = ref(""),
  edit = ref<any>({}),
  renameOnDisk = ref(true),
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
    if (current.value?.id !== t.id) removeQueuedTrack(t.id);
    sheet.value = "";
    return;
  }
  edit.value = {
    title: t.title,
    artist: t.artist,
    album: t.album,
    cover: t.cover,
  };
  renameOnDisk.value = true;
  openChild(a);
}
function renameNotice(e) {
  const detail = String(e?.message || "").trim();
  if (/permis|deneg|scoped|acceso|security|bloque/i.test(detail))
    return "Información guardada. Android no permitió renombrar el archivo físico; revisa el acceso al almacenamiento.";
  return (
    "Información guardada, pero no se pudo renombrar el archivo físico" +
    (detail ? ": " + detail : ".")
  );
}
async function saveEdit() {
  const t = target.value;
  if (!t) return;
  const title = String(edit.value.title ?? "").trim() || t.title;
  const metadata = { ...edit.value, title };
  Object.assign(t, metadata, { edits: { ...metadata } });
  sheet.value = "";
  if (!renameOnDisk.value || !native || t.demo) {
    await save();
    tell("Información actualizada");
    return;
  }
  try {
    const result = await renamePhysicalFile(t, title);
    if (result.name) t.name = result.name;
    remapTrackId(t.id, result.id);
    await save();
    tell(
      result.changed
        ? "Información y archivo actualizados"
        : "Información actualizada",
    );
  } catch (e) {
    await save();
    tell(renameNotice(e));
  }
}
async function remove() {
  const t = target.value;
  try {
    if (native) await bridge.remove({ id: t.id });
    else await files.removeItem(t.id);
    removeQueuedTrack(t.id);
    tracks.splice(tracks.indexOf(t), 1);
    lists.forEach((l) => (l.ids = l.ids.filter((id) => id !== t.id)));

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
function cycleRepeat() {
  state.repeat = (state.repeat + 1) % 3;
  syncQueue();
  tell(["Repetición apagada", "Repetir todo", "Repetir una"][state.repeat]);
}
const sheetHistory: string[] = [];
function openChild(name: string) {
  if (sheet.value) sheetHistory.push(sheet.value);
  sheet.value = name;
}
function back() {
  switch (
    backDestination({
      sheet: sheet.value,
      panel: panel.value,
      full: full.value,
      searching: searching.value,
      collection: group.value || folderPath.value,
    })
  ) {
    case "sheet":
      sheet.value = sheetHistory.pop() || "";
      break;
    case "panel":
      panel.value = "";
      break;
    case "player":
      full.value = false;
      break;
    case "search":
      searching.value = false;
      query.value = "";
      break;
    case "collection":
      backGroup();
      break;
    default:
      return false;
  }
  return true;
}
watch(
  sheet,
  (value) => {
    if (!value) sheetHistory.length = 0;
  },
  { flush: "sync" },
);
for (const layer of [full, panel, sheet]) {
  let opener: HTMLElement;
  watch(
    () => layer.value,
    (value, previous) => {
      if (value && !previous) opener = document.activeElement as HTMLElement;
      nextTick(() => {
        if (value) {
          const dialogs = document.querySelectorAll<HTMLElement>(
            "[role=dialog]:not([inert])",
          );
          dialogs[dialogs.length - 1]
            ?.querySelector<HTMLElement>("button")
            ?.focus({ preventScroll: true });
        } else opener?.focus({ preventScroll: true });
      });
    },
    { flush: "sync" },
  );
}
useBackNavigation(back);
const origin = computed(
  () => groupLabel(group.value) || folderPath.value || tab.value,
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
    <header :inert="full || !!sheet">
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
    <main class="wrap" :inert="full || !!sheet">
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
        <button class="primary" @click="start(rows, null, false, origin)">
          <Play fill="currentColor" />Reproducir todo</button
        ><button class="outline" @click="start(rows, null, true, origin)">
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
          @play="start(rows, t, false, origin)"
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
              @click="start(members(g), null, false, groupLabel(g))"
            >
              <Play />
            </button>
          </article></div
      ></template>
    </main>
    <MiniPlayer
      :inert="full || !!sheet"
      @expand="full = true"
      @repeat="cycleRepeat"
    />
    <Transition name="expand-player"
      ><FullPlayer
        v-if="full && current"
        :inert="!!panel || !!sheet"
        :line="
          lines[lineIndex]?.text ||
          current.lyric?.split('\n')[0]?.replace(/\[[^\]]*\]/g, '') ||
          ''
        "
        @close="back"
        @menu="select(current)"
        @favorite="favorite(current)"
        @sleep="sheet = menu[4]"
        @share="
          target = current;
          action(menu[2]);
        "
        @queue="panel = 'queue'"
        @lyrics="panel = 'lyrics'"
        @artwork="panel = 'artwork'"
    /></Transition>
    <ExpandedArtwork
      v-if="full && current && panel === 'artwork'"
      @close="back"
    />
    <LyricsSheet
      v-if="full && current && panel === 'lyrics'"
      :inert="!!sheet"
      :lines="lines"
      :active="lineIndex"
      @close="back"
      @search="
        target = current;
        sheet = 'Buscar letra';
      "
      @edit="
        target = current;
        manual = current.lyric || '';
        sheet = 'Editar letra';
      "
    />
    <QueueSheet
      v-if="full && current && panel === 'queue'"
      @close="back"
      @cleared="
        panel = '';
        full = false;
      "
    />
    <div v-if="sheet" class="backdrop" @click.self="back">
      <section class="sheet" role="dialog" :aria-label="sheet">
        <div class="between">
          <h2>{{ sheet }}</h2>
          <button aria-label="Cerrar" @click="back"><X /></button>
        </div>
        <template v-if="sheet === 'Ajustes'">
          <fieldset class="theme-picker">
            <legend>Apariencia y Color</legend>
            <div class="theme-options">
              <label v-for="theme in themes" :key="theme.id">
                <input
                  type="radio"
                  name="theme"
                  class="sr-only"
                  :value="theme.id"
                  :checked="activeTheme === theme.id"
                  @change="selectTheme(theme.id).catch(() => tell('No se pudo guardar el tema en la base de datos.'))"
                />
                <span class="theme-swatch" :data-theme="theme.id" aria-hidden="true">
                  <Check v-if="activeTheme === theme.id" />
                </span>
                {{ theme.name }}
              </label>
            </div>
          </fieldset>
          <button @click="scan"><FolderPlus />Re-escanear biblioteca</button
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
          ><button @click="openChild('Canciones ocultas')">
            Canciones ocultas</button
          ><button @click="openChild('Ecualizador')">Ecualizador</button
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
          ><label v-if="native && !target?.demo"
            ><input type="checkbox" v-model="renameOnDisk" /> Renombrar también
            el archivo en el teléfono</label
          ><button class="primary" @click="saveEdit">Guardar</button></template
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
        <LyricSearch
          v-if="sheet === 'Buscar letra'"
          :track="target"
          @saved="back"
        />
        <template v-if="sheet === 'Editar letra'">
          <textarea v-model="manual" rows="10"></textarea
          ><button
            @click="
              target.lyric = manual;
              target.manualLyric = true;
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
