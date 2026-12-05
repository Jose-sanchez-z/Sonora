import { readLibrary, persist } from "./storage";
import { reactive, computed, watch } from "vue";
import { audioBlob, bridge, db, native } from "./library";
import { mix } from "../domain/library";
export const tracks = reactive<any[]>([]),
  lists = reactive<any[]>([]);
export const settings = reactive({
  short: true,
  sort: "Más recientes",
  fade: 0,
  bands: [0, 0, 0, 0, 0],
});
export const state = reactive({
  origin: "Biblioteca",
  queue: [] as string[],
  original: [] as string[],
  index: 0,
  pos: 0,
  playing: false,
  shuffle: false,
  repeat: 0,
  rate: 1,
  sleep: "Apagado",
});
export const currentTrackId = computed(() => state.queue[state.index]);
export const current = computed(() =>
  tracks.find((t) => t.id === currentTrackId.value),
);
export const message = reactive({ text: "" });
let notice;
export function tell(s) {
  message.text = s;
  clearTimeout(notice);
  notice = setTimeout(() => (message.text = ""), 4000);
}
let tail: HTMLAudioElement;
let audio: HTMLAudioElement,
  context: AudioContext,
  filters: BiquadFilterNode[] = [],
  gain: GainNode,
  serial = 0,
  counted = false,
  elapsed = 0,
  last = 0,
  timer,
  loaded = "",
  ready = false;
const plain = (x) => JSON.parse(JSON.stringify(x));
export function save() {
  if (ready)
    return persist({
      tracks: plain(tracks),
      lists: plain(lists),
      settings: plain(settings),
    }).catch(() => tell("No hay espacio para guardar la biblioteca"));
}
let sessionTimer: ReturnType<typeof setTimeout>;
function scheduleSession() {
  clearTimeout(sessionTimer);
  sessionTimer = setTimeout(session, 200);
}
export function session() {
  clearTimeout(sessionTimer);
  if (ready)
    return db.setItem("session", {
      ...plain(state),
      playing: false,
      sleep: "Apagado",
    });
}
export async function init(demos) {
  const data: any = await readLibrary();
  tracks.push(...(data?.tracks || (native ? [] : demos)));
  lists.push(...(data?.lists || []));
  Object.assign(settings, data?.settings);
  const stored = await db.getItem("session");
  Object.assign(state, stored || { queue: tracks.map((t) => t.id) });
  ready = true;
  watch([tracks, lists, settings], save, { deep: true });
  watch(
    () => [
      state.queue,
      state.index,
      state.rate,
      state.shuffle,
      state.repeat,
      state.origin,
    ],
    scheduleSession,
  );
  document.addEventListener("visibilitychange", session);
  window.addEventListener("pagehide", session);
  if (native) {
    const reconcile = async () => {
      const totals = await bridge.totals();
      for (const t of tracks) {
        const total = totals[t.id] || 0;
        if (total > (t.nativeTotal || 0)) {
          t.plays = (t.plays || 0) + total - (t.nativeTotal || 0);
          t.nativeTotal = total;
        }
      }
    };
    await reconcile();
    setInterval(reconcile, 5000);
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden) reconcile();
    });
  }
  if (native)
    setInterval(async () => {
      try {
        const s = await bridge.status();
        if (s.id) {
          const i = state.queue.indexOf(s.id);
          if (i >= 0 && i !== state.index) {
            state.index = i;
            counted = false;
            elapsed = 0;
            last = 0;
          }
          state.playing = s.playing;
          tick(s.position);
        }
      } catch {}
    }, 500);
  if ("mediaSession" in navigator && !native)
    for (const [action, fn] of Object.entries({
      play: () => resume(),
      pause: () => pause(),
      nexttrack: () => step(1),
      previoustrack: () => step(-1),
      seekto: (d) => seek(d.seekTime),
    })) {
      try {
        navigator.mediaSession.setActionHandler(
          action as MediaSessionAction,
          fn,
        );
      } catch {}
    }
}
function tick(p) {
  if (!native && current.value && state.playing) {
    const delta = p - last;
    if (delta >= 0 && delta < 2) elapsed += delta;
    if (
      !counted &&
      elapsed >= Math.min(30, (current.value.duration || 60) / 2)
    ) {
      current.value.plays = (current.value.plays || 0) + 1;
      counted = true;
    }
  }
  last = p;
  state.pos = p;
  if (state.playing && Math.floor(p) % 4 === 0) scheduleSession();
}
function graph() {
  if (!context) {
    context = new AudioContext();
    filters = [60, 230, 910, 3600, 14000].map((hz, i) => {
      const f = context.createBiquadFilter();
      f.type = "peaking";
      f.frequency.value = hz;
      f.Q.value = 1;
      f.gain.value = settings.bands[i];
      return f;
    });
    filters.forEach((f, i) => f.connect(filters[i + 1] || context.destination));
  }
  return context.resume();
}
export function equalize() {
  filters.forEach((f, i) => (f.gain.value = settings.bands[i]));
  if (native)
    bridge
      .control({ action: "eq", bands: settings.bands })
      .catch(() => tell("Ecualizador no disponible"));
}
function dispose(a) {
  if (a) {
    a.onended = null;
    a.ontimeupdate = null;
    a.pause();
    URL.revokeObjectURL(a.src);
    a.removeAttribute("src");
    a.load();
  }
}
function advance() {
  return state.index + 1 < state.queue.length
    ? state.index + 1
    : state.repeat === 1
      ? 0
      : -1;
}
export async function play(index = state.index, position = 0, fade = false) {
  const ticket = ++serial,
    t = tracks.find((x) => x.id === state.queue[index]);
  if (!t) return;
  try {
    if (native) {
      await bridge.play({
        tracks: state.queue.map((id) => tracks.find((x) => x.id === id)),
        index,
        position,
        rate: state.rate,
        repeat: state.repeat,
        bands: settings.bands,
        fade: settings.fade,
      });
    } else {
      if (loaded === t.id && audio?.src) {
        state.index = index;
        if (audio.paused) {
          if (audio.ended) {
            elapsed = 0;
            last = 0;
            counted = false;
          }
          await context.resume();
          await audio.play();
          state.playing = true;
        }
        return;
      }
      const stillRequested = () =>
        ticket === serial &&
        state.queue.includes(t.id) &&
        (!fade || state.queue[advance()] === t.id);
      await graph();
      const blob = await audioBlob(t);
      if (!stillRequested()) return;
      if (!blob) throw Error("Archivo no disponible");
      const next = new Audio(URL.createObjectURL(blob));
      const node = context.createGain();
      context.createMediaElementSource(next).connect(node);
      node.connect(filters[0]);
      next.currentTime = position;
      next.playbackRate = state.rate;
      const old = audio,
        oldGain = gain;
      node.gain.value = fade && old ? 0 : 1;
      await next.play();
      if (!stillRequested()) {
        dispose(next);
        return;
      }
      if (tail) {
        dispose(tail);
        tail = null;
      }
      if (old) {
        old.ontimeupdate = null;
        old.onended = null;
        if (fade) {
          tail = old;
          oldGain.gain.linearRampToValueAtTime(
            0,
            context.currentTime + settings.fade,
          );
          node.gain.linearRampToValueAtTime(
            1,
            context.currentTime + settings.fade,
          );
          setTimeout(() => {
            if (tail === old) {
              dispose(old);
              tail = null;
            }
          }, settings.fade * 1000);
        } else dispose(old);
      }
      audio = next;
      gain = node;
      let transitioning = false;
      next.ontimeupdate = () => {
        tick(next.currentTime);
        if (
          !transitioning &&
          settings.fade &&
          advance() >= 0 &&
          state.queue[advance()] !== loaded &&
          state.repeat !== 2 &&
          state.sleep !== "Al terminar esta canción" &&
          next.duration - next.currentTime <= settings.fade
        ) {
          transitioning = true;
          play(advance(), 0, true).finally(() => {
            if (audio === next) transitioning = false;
          });
        }
      };
      next.onended = () => {
        state.playing = false;
        if (state.sleep === "Al terminar esta canción") {
          sleep("Apagado");
          return;
        }
        if (!transitioning) {
          if (state.repeat === 2) play(state.index);
          else if (advance() >= 0) play(advance());
        }
      };
      if ("mediaSession" in navigator)
        navigator.mediaSession.metadata = new MediaMetadata({
          title: t.title,
          artist: t.artist,
          album: t.album,
          artwork: t.cover ? [{ src: t.cover }] : [],
        });
    }
    loaded = t.id;
    state.index = state.queue.indexOf(t.id);
    state.pos = last = position;
    elapsed = 0;
    counted = false;
    state.playing = true;
    session();
  } catch (e) {
    tell(e.message || "No se pudo reproducir");
  }
}
export async function resume() {
  if (!current.value) return;
  if (native && loaded === current.value.id) {
    await bridge.control({ action: "resume" });
    return;
  }
  if (loaded === current.value.id && !native && audio && !audio.ended) {
    await context.resume();
    await audio.play();
    state.playing = true;
  } else await play(state.index, state.pos);
}
export function pause() {
  serial++;
  if (tail) {
    dispose(tail);
    tail = null;
  }
  if (native) bridge.control({ action: "pause" });
  else audio?.pause();
  state.playing = false;
  session();
}
export function toggle() {
  return state.playing ? pause() : resume();
}
export function seek(p) {
  state.pos = last = Number(p);
  if (native) bridge.control({ action: "seek", value: last });
  else if (audio) audio.currentTime = last;
  session();
}
export function speed(v) {
  state.rate = v;
  if (audio) audio.playbackRate = v;
  if (native) bridge.control({ action: "speed", value: v });
}
export function sleep(v) {
  clearTimeout(timer);
  state.sleep = v;
  if (native)
    bridge.control({
      action: "sleep",
      value: parseInt(v) || 0,
      end: v === "Al terminar esta canción",
    });
  else if (parseInt(v))
    timer = setTimeout(
      () => {
        pause();
        state.sleep = "Apagado";
      },
      parseInt(v) * 60000,
    );
}
export function step(n) {
  if (state.queue.length)
    play((state.index + n + state.queue.length) % state.queue.length);
}
export function start(items, selected?, random = false, origin = "Biblioteca") {
  if (!items.length) return;
  state.origin = origin;
  state.shuffle = random;
  state.original = items.map((x) => x.id);
  state.queue = (random ? mix(items) : items).map((x) => x.id);
  play(Math.max(0, state.queue.indexOf(selected?.id)));
}
export function shuffle() {
  const id = current.value?.id;
  state.shuffle = !state.shuffle;
  if (state.shuffle) {
    state.original = [...state.queue];
    state.queue = [id, ...mix(state.queue.filter((x) => x !== id))].filter(
      Boolean,
    );
  } else {
    state.queue = state.original.filter((id) => state.queue.includes(id));
  }
  state.index = Math.max(0, state.queue.indexOf(id));
  syncQueue();
}
export function syncQueue(renamed?: { oldId: string; newId: string }) {
  if (native)
    bridge.control({
      action: "queue",
      ids: state.queue,
      renamed,
      repeat: state.repeat,
    });
}

export function remapTrackId(oldId, newId) {
  if (!oldId || !newId || oldId === newId) return;
  const track = tracks.find((t) => t.id === oldId);
  if (!track) return;
  track.id = newId;
  lists.forEach(
    (l) => (l.ids = l.ids.map((id) => (id === oldId ? newId : id))),
  );
  state.queue = state.queue.map((id) => (id === oldId ? newId : id));
  state.original = state.original.map((id) => (id === oldId ? newId : id));
  const wasLoaded = loaded === oldId;
  if (wasLoaded) loaded = newId;
  if (native && state.queue.includes(newId)) syncQueue({oldId,newId});
  save();
  session();
}

// Queue edits preserve the active source. Only explicit transport commands load audio.
export function reorderQueue(from: number, to: number) {
  const active = currentTrackId.value;
  const order = [...state.queue];
  if (
    from === to ||
    from < 0 ||
    from >= order.length ||
    to < 0 ||
    to >= order.length
  )
    return;
  const [moved] = order.splice(from, 1);
  order.splice(to, 0, moved);
  state.queue = order;
  state.index = order.indexOf(active);
  if (!state.shuffle) state.original = [...order];
}

export function removeQueuedTrack(id: string) {
  const active = currentTrackId.value;
  if (!state.queue.includes(id)) return;
  const nextIndex = state.index;
  if (id === active) pause();
  state.queue = state.queue.filter((entry) => entry !== id);
  state.original = state.original.filter((entry) => entry !== id);
  state.index =
    id === active
      ? Math.max(0, Math.min(nextIndex, state.queue.length - 1))
      : state.queue.indexOf(active);
  if (id === active) {
    state.pos = 0;
    loaded = "";
  }
  syncQueue();
}

export function clearQueue() {
  pause();
  if (native) bridge.control({ action: "clearQueue" });
  else if (audio) {
    dispose(audio);
    audio = undefined;
  }
  loaded = "";
  state.queue = [];
  state.original = [];
  state.index = 0;
  state.pos = 0;
  state.shuffle = false;
  session();
}
