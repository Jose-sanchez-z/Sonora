import { db } from "./library";
import localforage from "localforage";
const art = localforage.createInstance({
  name: "sonora",
  storeName: "artwork",
  driver: localforage.INDEXEDDB,
});
const keys = new Map<string, string>();
let writing = Promise.resolve();
async function pack(cover) {
  if (!cover?.startsWith("data:")) return cover;
  if (!keys.has(cover)) {
    const hash = new Uint8Array(
      await crypto.subtle.digest("SHA-256", new TextEncoder().encode(cover)),
    );
    const key =
      "art:" +
      Array.from(hash, (b) => b.toString(16).padStart(2, "0")).join("");
    await art.setItem(key, cover);
    keys.set(cover, key);
  }
  return keys.get(cover);
}
async function unpack(key) {
  if (!key?.startsWith("art:")) return key;
  const data = await art.getItem<string>(key);
  if (data) keys.set(data, key);
  return data || "";
}
export function persist(snapshot) {
  // Write referenced artwork first. A single IndexedDB write publishes the library revision.
  const next = writing.then(async () => {
    for (const track of snapshot.tracks) {
      track.cover = await pack(track.cover);
      if (track.edits?.cover) track.edits.cover = await pack(track.edits.cover);
    }
    await db.setItem("library", { version: 1, ...snapshot });
  });
  writing = next.catch(() => {});
  return next;
}
export async function readLibrary() {
  const data: any = await db.getItem("library");
  if (data)
    for (const t of data.tracks) {
      t.cover = await unpack(t.cover);
      if (t.edits?.cover) t.edits.cover = await unpack(t.edits.cover);
    }
  return data;
}
