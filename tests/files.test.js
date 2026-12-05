import test from "node:test";
import assert from "node:assert/strict";
import {
  fileExtension,
  renamedAudioFile,
  sanitizeFileName,
} from "../src/domain/files.js";

test("sanitiza los caracteres no válidos de Android", () => {
  assert.equal(sanitizeFileName('  A/B\\C:D*E?F"G<H>I|J  '), "ABCDEFGHIJ");
  assert.equal(sanitizeFileName("..."), "Sin título");
});

test("conserva la extensión original del audio", () => {
  assert.equal(fileExtension("Tema.FLAC"), ".flac");
  assert.equal(renamedAudioFile("Otro título", "Tema viejo.M4A"), "Otro título.m4a");
  assert.equal(
    renamedAudioFile("Tema viejo.m4a", "Tema viejo.m4a"),
    "Tema viejo.m4a",
  );
});
