const strings = ["title", "artist", "album", "lyric"];
const safeObject = (v) =>
  v !== null && typeof v === "object" && !Array.isArray(v);
export function validateBackup(b) {
  if (
    !safeObject(b) ||
    b.version !== 1 ||
    !Array.isArray(b.tracks) ||
    !Array.isArray(b.lists) ||
    !safeObject(b.settings)
  )
    throw Error("Formato desconocido");
  for (const t of b.tracks) {
    if (
      !safeObject(t) ||
      typeof t.id !== "string" ||
      strings.some((k) => k in t && typeof t[k] !== "string")
    )
      throw Error("Pista inválida");
    if (["plays", "offset"].some((k) => k in t && !Number.isFinite(t[k])))
      throw Error("Estadística inválida");
    if (
      t.edits &&
      (!safeObject(t.edits) ||
        Object.entries(t.edits).some(
          ([k, v]) =>
            !["title", "artist", "album", "cover"].includes(k) ||
            typeof v !== "string",
        ))
    )
      throw Error("Edición inválida");
  }
  if (
    !b.lists.every(
      (l) =>
        safeObject(l) &&
        typeof l.name === "string" &&
        Array.isArray(l.ids) &&
        l.ids.every((i) => typeof i === "string"),
    )
  )
    throw Error("Playlist inválida");
  if (
    !Array.isArray(b.settings.bands) ||
    b.settings.bands.length !== 5 ||
    b.settings.bands.some((v) => !Number.isFinite(v) || Math.abs(v) > 12) ||
    ![0, 3, 5].includes(b.settings.fade) ||
    typeof b.settings.short !== "boolean"
  )
    throw Error("Ajustes inválidos");
  return b;
}
export function matchTrack(rows, s) {
  const exact = rows.find((t) => t.id === s.id);
  if (exact) return exact;
  const candidates = rows.filter(
    (t) =>
      (s.name && t.name === s.name && Math.abs(t.duration - s.duration) < 2) ||
      (t.title === s.title && t.artist === s.artist && t.album === s.album),
  );
  if (candidates.length === 1) return candidates[0];
}
export function applyTrack(t, s) {
  for (const k of ["favorite", "hidden", "plays", "lyric", "offset", "edits"])
    if (k in s) t[k] = s[k];
  Object.assign(t, t.edits);
}
