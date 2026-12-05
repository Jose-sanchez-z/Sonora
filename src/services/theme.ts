import { ref } from "vue";
import { db } from "./library";

export const themes = [
  { id: "spotify", name: "Verde Spotify" },
  { id: "crimson", name: "Rojo Carmesí" },
  { id: "violet", name: "Violeta Eléctrico" },
  { id: "cyan", name: "Cian Oceánico" },
  { id: "amber", name: "Ámbar Dorado" },
] as const;

type ThemeId = (typeof themes)[number]["id"];
export const activeTheme = ref<ThemeId>("spotify");
const root = document.documentElement;

function applyTheme(value: unknown) {
  const id = themes.find((theme) => theme.id === value)?.id ?? "spotify";
  activeTheme.value = id;
  root.dataset.theme = id;
  document.querySelector('meta[name="theme-color"]')?.setAttribute(
    "content", getComputedStyle(root).getPropertyValue("--palette-base").trim(),
  );
  try {
    // A synchronous mirror lets the HTML use the saved backdrop before first paint.
    localStorage.setItem("sonora.theme", id);
  } catch {
    // IndexedDB is independent of localStorage.
  }
}

export async function restoreTheme() {
  const saved = await db.getItem<string>("theme").catch(() => null);
  applyTheme(saved ?? root.dataset.theme);
  root.classList.add("theme-ready");
}

export function selectTheme(id: ThemeId) {
  applyTheme(id);
  return db.setItem("theme", id);
}
