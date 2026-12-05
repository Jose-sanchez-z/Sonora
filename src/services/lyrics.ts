let request: AbortController;
export async function fetchLyrics(t, manual = false) {
  request?.abort();
  if (!t || t.lyric || (!manual && (t.demo || t.instrumental))) return;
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
      return t.lyric
        ? ""
        : d.instrumental
          ? "Pista instrumental"
          : "Letra no disponible";
    }
    return res.status === 404
      ? "Letra no encontrada"
      : "No se pudo consultar LRCLIB";
  } catch {
    return "No se pudo completar la búsqueda";
  }
}

export interface LyricMatch {
  id: number;
  trackName: string;
  artistName: string;
  syncedLyrics: string | null;
  plainLyrics: string | null;
}
export async function searchLyrics(
  title: string,
  artist: string,
  signal: AbortSignal,
): Promise<LyricMatch[]> {
  const params = new URLSearchParams({ track_name: title });
  if (artist) params.set("artist_name", artist);
  const res = await fetch("https://lrclib.net/api/search?" + params, {
    signal,
  });
  if (!res.ok) throw new Error("Búsqueda no disponible");
  const rows: LyricMatch[] = await res.json();
  return rows.filter((r) => r.syncedLyrics || r.plainLyrics);
}
