import { bridge, native } from "./library";
import { renamedAudioFile } from "../domain/files";

export type RenameResult = {
  id: string;
  name: string;
  changed: boolean;
};

function filePath(id: string) {
  if (!id || id.startsWith("content://") || id.startsWith("web:")) return "";
  if (id.startsWith("file://")) {
    try {
      return decodeURIComponent(new URL(id).pathname);
    } catch {
      return decodeURIComponent(id.slice("file://".length));
    }
  }
  return id.startsWith("/") ? id : "";
}

async function renameWithFilesystem(track, name: string) {
  const path = filePath(track.id);
  const match = /^(?:\/storage\/emulated\/\d+|\/sdcard)\/(.+)$/i.exec(path);
  if (!match) throw Error("El archivo no está en el almacenamiento compartido");
  const { Filesystem, Directory } = await import("@capacitor/filesystem");
  const from = match[1];
  const to = from.includes("/")
    ? from.slice(0, from.lastIndexOf("/") + 1) + name
    : name;
  await Filesystem.rename({
    from,
    to,
    directory: Directory.ExternalStorage,
    toDirectory: Directory.ExternalStorage,
  });
}

/**
 * Renames the real audio file while keeping its extension. Content URIs go
 * through the native MediaStore bridge; file paths try Capacitor Filesystem
 * first and fall back to the native Java rename when shared storage blocks it.
 */
export async function renamePhysicalFile(
  track,
  title: string,
): Promise<RenameResult> {
  const currentName = track.name || "";
  const name = renamedAudioFile(title, currentName);
  if (track.demo || !name || name === currentName)
    return { id: track.id, name: currentName, changed: false };

  if (!native) return { id: track.id, name: currentName, changed: false };

  if (track.id?.startsWith("content://")) {
    const result = await bridge.renameFile({ id: track.id, name });
    return {
      id: String(result?.id || track.id),
      name: String(result?.name || name),
      changed: true,
    };
  }

  if (track.id?.startsWith("file://") || track.id?.startsWith("/")) {
    try {
      await renameWithFilesystem(track, name);
      return { id: track.id, name, changed: true };
    } catch {
      const result = await bridge.renameFile({ id: track.id, name });
      return {
        id: String(result?.id || track.id),
        name: String(result?.name || name),
        changed: true,
      };
    }
  }

  return { id: track.id, name: currentName, changed: false };
}
