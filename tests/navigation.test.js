import test from "node:test";
import assert from "node:assert/strict";
import { backDestination } from "../src/domain/navigation.js";
test("Atrás consume solo la capa superior y minimiza únicamente en la raíz", () => {
  const view = {
    full: true,
    panel: "lyrics",
    sheet: "Editar letra",
    collection: "Álbum",
    searching: true,
  };
  for (const [key, destination] of [
    ["sheet", "sheet"],
    ["panel", "panel"],
    ["full", "player"],
    ["searching", "search"],
    ["collection", "collection"],
  ]) {
    assert.equal(backDestination(view), destination);
    view[key] = false;
  }
  assert.equal(backDestination(view), "home");
});
