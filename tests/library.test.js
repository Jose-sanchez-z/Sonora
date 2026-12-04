import test from "node:test";
import assert from "node:assert/strict";
import {
  visible,
  parseLyrics,
  exportText,
  mix,
} from "../src/domain/library.js";
test("filtro reversible y límite inclusivo de 45 segundos", () => {
  const tracks = [
    { duration: 44 },
    { duration: 45 },
    { duration: 0 },
    { duration: 50, hidden: true },
  ];
  assert.deepEqual(visible(tracks, true), tracks.slice(1, 3));
  assert.deepEqual(visible(tracks, false), tracks.slice(0, 3));
});
test("LRC con offset, centésimas y múltiples marcas", () => {
  assert.deepEqual(parseLyrics("[offset:500]\n[00:01.50][01:00.05] Voz"), [
    { time: 1, text: "Voz" },
    { time: 59.55, text: "Voz" },
  ]);
});
test("exportación UTF-8 en el orden de la playlist", () => {
  assert.equal(
    exportText([
      { artist: "Luna\nNorte", title: "Órbita" },
      { artist: "B", title: "C" },
    ]),
    "Luna Norte - Órbita\nB - C",
  );
});
test("aleatorio preserva entradas y orden original", () => {
  const q = ["a", "b", "a", "c"];
  assert.deepEqual(mix(q).sort(), ["a", "a", "b", "c"]);
  assert.deepEqual(q, ["a", "b", "a", "c"]);
});
test("un archivo ausente queda fuera hasta que vuelva al dispositivo", () => {
  const t = { available: false, duration: 70 };
  assert.deepEqual(visible([t], true), []);
  t.available = true;
  assert.deepEqual(visible([t], true), [t]);
});
