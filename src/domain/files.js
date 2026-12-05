const invalidFileName = /[\\/:*?"<>|\u0000-\u001f]/g;

export function sanitizeFileName(value) {
  return (
    String(value ?? "")
      .replace(invalidFileName, "")
      .replace(/\s+/g, " ")
      .replace(/[. ]+$/g, "")
      .trim()
      .slice(0, 120) || "Sin título"
  );
}

export function fileExtension(name = "") {
  const match = String(name).match(/\.([a-z0-9]{1,8})$/i);
  return match ? "." + match[1].toLowerCase() : "";
}

export function renamedAudioFile(title, currentName = "") {
  const extension = fileExtension(currentName);
  let stem = String(title ?? "").trim();
  if (extension && stem.toLowerCase().endsWith(extension.toLowerCase()))
    stem = stem.slice(0, -extension.length);
  return sanitizeFileName(stem) + extension;
}
