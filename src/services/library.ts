import localforage from "localforage";
import { Capacitor, registerPlugin } from "@capacitor/core";
export const native = Capacitor.getPlatform() === "android";
export const bridge = registerPlugin<any>("Sonora");
export const db = localforage.createInstance({
  name: "sonora",
  storeName: "library",
  driver: localforage.INDEXEDDB,
});
export const files = localforage.createInstance({
  name: "sonora",
  storeName: "audio",
  driver: localforage.INDEXEDDB,
});
export const demos = [
  ["horizonte", "Horizonte", "Luna Norte", "Paisajes sonoros", 186],
  ["mareas", "Mareas", "Azul Índigo", "Entre mareas", 162],
  ["orbita", "Órbita", "Vera Sol", "Satélites", 214],
].map(([id, title, artist, album, duration], i) => ({
  id,
  title,
  artist,
  album,
  duration,
  cover: "/art/" + id + ".webp",
  folder: "Sonora",
  demo: true,
  added: 3 - i,
  plays: 0,
}));
export async function audioBlob(t) {
  if (!t.demo) return files.getItem<Blob>(t.id);
  const rate = 8000,
    length = t.duration * rate,
    buffer = new ArrayBuffer(44 + length * 2),
    d = new DataView(buffer);
  const tag = (at, s) =>
    [...s].forEach((c, i) => d.setUint8(at + i, c.charCodeAt(0)));
  tag(0, "RIFF");
  d.setUint32(4, 36 + length * 2, true);
  tag(8, "WAVE");
  tag(12, "fmt ");
  d.setUint32(16, 16, true);
  d.setUint16(20, 1, true);
  d.setUint16(22, 1, true);
  d.setUint32(24, rate, true);
  d.setUint32(28, rate * 2, true);
  d.setUint16(32, 2, true);
  d.setUint16(34, 16, true);
  tag(36, "data");
  d.setUint32(40, length * 2, true);
  const root = [130.81, 146.83, 164.81][demos.findIndex((x) => x.id === t.id)];
  for (let i = 0; i < length; i++) {
    const s = i / rate,
      f = root * [1, 1.25, 1.5, 1.875][Math.floor(s / 2) % 4];
    d.setInt16(
      44 + i * 2,
      3200 *
        (Math.sin(2 * Math.PI * f * s) + 0.4 * Math.sin(4 * Math.PI * f * s)) *
        Math.min(1, s, length / rate - s) *
        (0.35 + 0.65 * Math.exp(-(s % 2))),
      true,
    );
  }
  return new Blob([buffer], { type: "audio/wav" });
}
export async function readTrack(file: File) {
  const path = file.webkitRelativePath || file.name;
  const { parseBlob } = await import("music-metadata-browser");
  const data = await parseBlob(file, { duration: true }).catch(() => null);
  const picture = data?.common.picture?.[0];
  let cover = "";
  if (picture)
    cover = await dataUrl(
      new Blob([new Uint8Array(picture.data)], { type: picture.format }),
    );
  const id = "web:" + path;
  await files.setItem(id, file);
  return {
    id,
    title: data?.common.title || file.name.replace(/\.[^.]+$/, ""),
    artist: data?.common.artist || "Artista desconocido",
    album: data?.common.album || "Sin álbum",
    albumArtist:
      data?.common.albumartist || data?.common.artist || "Artista desconocido",
    duration: data?.format.duration || 0,
    folder: path.split("/").slice(0, -1).join("/") || "Importadas",
    cover,
    name: file.name,
    size: file.size,
    modified: file.lastModified,
    added: Date.now(),
    plays: 0,
  };
}
export function dataUrl(blob) {
  return new Promise<string>((resolve, reject) => {
    const r = new FileReader();
    r.onload = () => resolve(String(r.result));
    r.onerror = reject;
    r.readAsDataURL(blob);
  });
}
export async function deliver(name, blob) {
  if (native) {
    const { Filesystem, Directory } = await import("@capacitor/filesystem");
    const { Share } = await import("@capacitor/share");
    const data = (await dataUrl(blob)).split(",")[1];
    const { uri } = await Filesystem.writeFile({
      directory: Directory.Cache,
      path: name.replace(/[/\\]/g, "_"),
      data,
    });
    await Share.share({ files: [uri] });
    return;
  }
  const url = URL.createObjectURL(blob),
    a = document.createElement("a");
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}
