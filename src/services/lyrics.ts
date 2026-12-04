let request: AbortController;
export async function fetchLyrics(t) {
  request?.abort();
  if (!t || t.demo || t.lyric || t.instrumental) return;
  request = new AbortController();
  try {
    const params = new URLSearchParams({
      artist_name: t.artist,
      track_name: t.title,
      album_name: t.album,
      duration: String(Math.round(t.duration)),
    });
    const res = await fetch("https://lrclib.net/api/get?" + params, {
      signal: request.signal,
    });
    if (res.ok) {
      const d = await res.json();
      if (!t.lyric) t.lyric = d.syncedLyrics || d.plainLyrics || "";
      t.instrumental = d.instrumental;
    }
  } catch {}
}
