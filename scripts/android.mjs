import sharp from "sharp";
import { readFile, writeFile } from "node:fs/promises";
const root = "android/app/src/main",
  res = root + "/res";
for (const [density, size] of Object.entries({
  mdpi: 48,
  hdpi: 72,
  xhdpi: 96,
  xxhdpi: 144,
  xxxhdpi: 192,
})) {
  for (const [name, factor] of [
    ["ic_launcher", 1],
    ["ic_launcher_round", 1],
    ["ic_launcher_foreground", 2.25],
  ]) {
    let image = sharp("assets/icon-only.svg").resize(Math.round(size * factor));
    if (name.endsWith("round"))
      image = image.composite([
        {
          input: Buffer.from(
            '<svg width="' +
              size +
              '" height="' +
              size +
              '"><circle cx="50%" cy="50%" r="50%"/></svg>',
          ),
          blend: "dest-in",
        },
      ]);
    await image.png().toFile(res + "/mipmap-" + density + "/" + name + ".png");
  }
}
await writeFile(
  res + "/values/ic_launcher_background.xml",
  '<resources><color name="ic_launcher_background">#090A0F</color></resources>\n',
);
const file = root + "/AndroidManifest.xml";
let xml = await readFile(file, "utf8");
for (const perm of [
  "READ_MEDIA_AUDIO",
  "READ_EXTERNAL_STORAGE",
  "WRITE_EXTERNAL_STORAGE",
  "FOREGROUND_SERVICE",
  "FOREGROUND_SERVICE_MEDIA_PLAYBACK",
  "WAKE_LOCK",
  "POST_NOTIFICATIONS",
  "INTERNET",
]) {
  const name = "android.permission." + perm;
  if (!xml.includes('"' + name + '"'))
    xml = xml.replace(
      "</manifest>",
      '    <uses-permission android:name="' +
        name +
        '"' +
        (perm === "READ_EXTERNAL_STORAGE"
          ? ' android:maxSdkVersion="32"'
          : perm === "WRITE_EXTERNAL_STORAGE"
            ? ' android:maxSdkVersion="28"'
            : "") +
        " />\n</manifest>",
    );
}
if (!xml.includes('".PlaybackService"'))
  xml = xml.replace(
    "</application>",
    '    <service android:name=".PlaybackService" android:foregroundServiceType="mediaPlayback" android:exported="false"><intent-filter><action android:name="androidx.media3.session.MediaSessionService"/></intent-filter></service>\n    </application>',
  );
await writeFile(file, xml);
