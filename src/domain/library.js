export function parseLyrics(text = "") {
  const offset = Number(text.match(/\[offset:([+-]?\d+)\]/i)?.[1] || 0) / 1000;
  return text
    .split(/\r?\n/)
    .flatMap((line) => {
      const body = line.replace(/\[\d+:\d+(?:[.:]\d+)?\]/g, "").trim();
      return [...line.matchAll(/\[(\d+):(\d+)(?:[.:](\d+))?\]/g)].map((m) => ({
        time:
          60 * Number(m[1]) +
          Number(m[2]) +
          Number("0." + (m[3] || 0)) -
          offset,
        text: body,
      }));
    })
    .sort((a, b) => a.time - b.time);
}
export function exportText(tracks) {
  return tracks
    .map((t) =>
      [t.artist, t.title]
        .map((s) => s.replace(/[\r\n]+/g, " ").trim())
        .join(" - "),
    )
    .join("\n");
}
export function visible(tracks, short) {
  return tracks.filter(
    (t) =>
      t.available !== false &&
      !t.hidden &&
      (!short || !t.duration || t.duration >= 45),
  );
}
export function mix(items) {
  const result = [...items];
  for (let i = result.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [result[i], result[j]] = [result[j], result[i]];
  }
  return result;
}
export function clock(n) {
  return (
    Math.floor((n || 0) / 60) +
    ":" +
    String(Math.floor((n || 0) % 60)).padStart(2, "0")
  );
}
