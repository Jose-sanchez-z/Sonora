import { test } from "node:test";
import assert from "node:assert/strict";
import {
  validateBackup,
  matchTrack,
  applyTrack,
} from "../src/services/backup.js";
const base = {
  version: 1,
  tracks: [],
  lists: [],
  settings: { bands: [0, 0, 0, 0, 0], short: true, fade: 3 },
};
test("valida toda la estructura del respaldo antes de aplicarlo", () => {
  assert.equal(validateBackup(base), base);
  assert.throws(() =>
    validateBackup({ ...base, tracks: [{ id: "a", edits: { id: "otro" } }] }),
  );
  assert.throws(() =>
    validateBackup({ ...base, lists: [{ name: "Lista", ids: [null] }] }),
  );
});
test("vincula cambios de dispositivo y conserva coincidencias ambiguas pendientes", () => {
  const s = {
    id: "antiguo",
    name: "pista.wav",
    title: "Título",
    artist: "Artista",
    album: "Álbum",
    duration: 52,
    edits: { title: "Mi título" },
    favorite: true,
  };
  const t = { ...s, id: "nuevo", title: "Original" };
  assert.equal(matchTrack([t], s), t);
  assert.equal(matchTrack([t, { ...t, id: "otro" }], s), undefined);
  applyTrack(t, s);
  assert.equal(t.title, "Mi título");
  assert.equal(t.id, "nuevo");
});
