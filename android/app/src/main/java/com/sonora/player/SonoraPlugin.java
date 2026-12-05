package com.sonora.player;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.media3.common.*;
import androidx.media3.session.*;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;
import com.google.common.util.concurrent.ListenableFuture;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import org.json.*;

@CapacitorPlugin(
    name = "Sonora",
    permissions = {
      @Permission(
          alias = "legacyWrite",
          strings = {Manifest.permission.WRITE_EXTERNAL_STORAGE}),
      @Permission(
          alias = "audio",
          strings = {Manifest.permission.READ_MEDIA_AUDIO}),
      @Permission(
          alias = "legacy",
          strings = {Manifest.permission.READ_EXTERNAL_STORAGE})
    })
public class SonoraPlugin extends Plugin {
  final java.util.concurrent.ExecutorService io = Executors.newSingleThreadExecutor();
  ListenableFuture<MediaController> controller;
  ActivityResultLauncher<IntentSenderRequest> consent;
  PluginCall pendingDelete;
  Uri pendingUri;

  @Override
  public void load() {
    consent =
        bridge.registerForActivityResult(
            new ActivityResultContracts.StartIntentSenderForResult(),
            result -> {
              PluginCall call = pendingDelete;
              pendingDelete = null;
              if (call == null) return;
              if (result.getResultCode() != Activity.RESULT_OK) {
                call.reject("Eliminación cancelada");
                return;
              }
              try {
                if (Build.VERSION.SDK_INT == 29)
                  getContext().getContentResolver().delete(pendingUri, null, null);
                call.resolve();
              } catch (Exception e) {
                call.reject("Error al eliminar", e);
              }
            });
  }

  @PluginMethod
  public void folder(PluginCall call) {
    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    pick.addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    startActivityForResult(call, pick, "readFolder");
  }

  @ActivityCallback
  private void readFolder(PluginCall call, ActivityResult result) {
    if (call == null) return;
    if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
      call.reject("Selección cancelada");
      return;
    }
    Uri tree = result.getData().getData();
    try {
      getContext()
          .getContentResolver()
          .takePersistableUriPermission(
              tree,
              result.getData().getFlags()
                  & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                      | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
    } catch (SecurityException e) {
      call.reject("No se pudo conservar el acceso", e);
      return;
    }
    getContext()
        .getSharedPreferences("library", 0)
        .edit()
        .putString("tree", tree.toString())
        .apply();
    scanTree(call, tree);
  }

  // Only the current page crosses the Capacitor bridge. A disk-backed snapshot lets
  // both MediaStore and recursive document scans close their cursors before paging.
  private File scanFile;
  private BufferedReader scanReader;
  private String scanId;

  private void closeScan() throws IOException {
    if (scanReader != null) scanReader.close();
    scanReader = null;
    if (scanFile != null) scanFile.delete();
    scanFile = null;
    scanId = null;
  }

  private BufferedWriter startScan() throws IOException {
    closeScan();
    scanFile = new File(getContext().getCacheDir(), "sonora-audio-index.tmp");
    scanId = UUID.randomUUID().toString();
    return new BufferedWriter(
        new OutputStreamWriter(new FileOutputStream(scanFile), StandardCharsets.UTF_8));
  }

  private void writeTrack(BufferedWriter writer, JSObject track) throws IOException {
    writer.write(track.toString());
    writer.newLine();
  }

  private void page(PluginCall call) throws Exception {
    if (scanReader == null)
      scanReader =
          new BufferedReader(
              new InputStreamReader(new FileInputStream(scanFile), StandardCharsets.UTF_8));
    JSArray items = new JSArray();
    ScanPage page = ScanPage.read(scanReader);
    for (String line : page.records) items.put(new JSONObject(line));
    if (page.finished) closeScan();
    call.resolve(new JSObject().put("items", items).put("next", scanId));
  }

  @PluginMethod
  public void scanPage(PluginCall call) {
    io.execute(
        () -> {
          try {
            if (scanId == null || !scanId.equals(call.getString("next")))
              throw new IOException("El escaneo ha cambiado");
            page(call);
          } catch (Exception e) {
            call.reject("Error de lectura del índice", e);
          }
        });
  }

  void scanTree(PluginCall call, Uri tree) {
    io.execute(
        () -> {
          try {
            try (BufferedWriter items = startScan()) {
              String root = android.provider.DocumentsContract.getTreeDocumentId(tree);
              visit(tree, root, root, items);
            }
            page(call);
          } catch (Exception e) {
            call.reject("Error de lectura de carpeta", e);
          }
        });
  }

  void visit(Uri tree, String parent, String path, BufferedWriter items) throws Exception {
    ContentResolver resolver = getContext().getContentResolver();
    Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
    Map<String, Uri> sidecars = new HashMap<>();
    try (Cursor names =
        resolver.query(children, new String[] {"document_id", "_display_name"}, null, null, null)) {
      while (names != null && names.moveToNext()) {
        String name = names.getString(1).toLowerCase(Locale.ROOT);
        if (name.endsWith(".lrc"))
          sidecars.put(
              name.substring(0, name.length() - 4),
              android.provider.DocumentsContract.buildDocumentUriUsingTree(
                  tree, names.getString(0)));
      }
    }
    try (Cursor c =
        resolver.query(
            children,
            new String[] {"document_id", "_display_name", "mime_type", "last_modified"},
            null,
            null,
            null)) {
      while (c != null && c.moveToNext()) {
        String id = c.getString(0), name = c.getString(1), mime = c.getString(2);
        Uri uri = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id);
        if ("vnd.android.document/directory".equals(mime)) {
          visit(tree, id, path + "/" + name, items);
          continue;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.matches(".*\\.(mp3|m4a|flac|ogg|wav)$")) continue;
        JSObject t = new JSObject();
        Uri media = Build.VERSION.SDK_INT >= 29 ? MediaStore.getMediaUri(getContext(), uri) : null;
        t.put("id", media == null ? uri.toString() : media.toString());
        t.put("folder", path);
        t.put("name", name);
        t.put("added", c.getLong(3));
        t.put("modified", c.getLong(3));
        t.put("plays", 0);
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
          m.setDataSource(getContext(), uri);
          String title = m.extractMetadata(7),
              artist = m.extractMetadata(2),
              album = m.extractMetadata(1),
              duration = m.extractMetadata(9);
          t.put("title", title == null ? name : title);
          t.put("artist", artist == null ? "Artista desconocido" : artist);
          t.put("album", album == null ? "Sin álbum" : album);
          t.put("duration", duration == null ? 0 : Long.parseLong(duration) / 1000.0);
          setCover(t, m.getEmbeddedPicture());
        } catch (RuntimeException e) {
          continue;
        } finally {
          m.release();
        }
        Uri lyric = sidecars.get(lower.substring(0, lower.lastIndexOf('.')));
        if (lyric != null) {
          try (Reader r =
              new InputStreamReader(resolver.openInputStream(lyric), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[2048];
            int n;
            while (text.length() < 65536
                && (n = r.read(buffer, 0, Math.min(buffer.length, 65536 - text.length()))) != -1)
              text.append(buffer, 0, n);
            t.put("lyric", text.toString());
          } catch (IOException ignored) {
          }
        }
        writeTrack(items, t);
      }
    }
  }

  @PluginMethod
  public void scan(PluginCall call) {
    String alias = Build.VERSION.SDK_INT >= 33 ? "audio" : "legacy";
    if (getPermissionState(alias) != PermissionState.GRANTED) {
      requestPermissionForAlias(alias, call, "afterPermission");
      return;
    }
    list(call);
  }

  @PermissionCallback
  private void afterPermission(PluginCall call) {
    if (getPermissionState(Build.VERSION.SDK_INT >= 33 ? "audio" : "legacy")
        == PermissionState.GRANTED) list(call);
    else call.reject("Permiso de audio denegado");
  }

  void list(PluginCall call) {
    io.execute(
        () -> {
          try {
            try (BufferedWriter items = startScan()) {
              Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
              String dir = Build.VERSION.SDK_INT >= 29 ? "relative_path" : "_data";
              String[] columns = {
                "_id",
                "title",
                "artist",
                "album",
                "duration",
                "date_modified",
                "_display_name",
                dir,
                "date_added"
              };
              try (Cursor c =
                  getContext()
                      .getContentResolver()
                      .query(base, columns, null, null, "date_added DESC")) {
                while (c != null && c.moveToNext()) {
                  Uri uri = ContentUris.withAppendedId(base, c.getLong(0));
                  JSObject t = new JSObject();
                  String file = c.getString(6);
                  if (file == null
                      || !file.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|m4a|flac|ogg|wav)$"))
                    continue;
                  t.put("id", uri.toString());
                  t.put("title", c.getString(1));
                  t.put("artist", c.getString(2));
                  t.put("album", c.getString(3));
                  t.put("duration", c.getLong(4) / 1000.0);
                  t.put("modified", c.getLong(5) * 1000);
                  t.put("name", file);
                  String folder = c.getString(7);
                  if (Build.VERSION.SDK_INT < 29 && folder != null)
                    folder = new java.io.File(folder).getParent();
                  t.put("folder", folder == null ? "Audio" : folder);
                  t.put("added", c.getLong(8) * 1000);
                  t.put("plays", 0);
                  MediaMetadataRetriever reader = new MediaMetadataRetriever();
                  try {
                    reader.setDataSource(getContext(), uri);
                    setCover(t, reader.getEmbeddedPicture());
                  } catch (Exception ignored) {
                  } finally {
                    reader.release();
                  }
                  writeTrack(items, t);
                }
              }
            }
            page(call);
          } catch (Exception e) {
            call.reject("No se pudo escanear", e);
          }
        });
  }

  private void setCover(JSObject track, byte[] bytes) {
    if (bytes == null) return;
    android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    options.inJustDecodeBounds = false;
    options.inSampleSize = 1;
    while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 640)
      options.inSampleSize *= 2;
    android.graphics.Bitmap image =
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    if (image == null) return;
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    try {
      image.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
      byte[] jpeg = out.toByteArray();
      String hash =
          Base64.encodeToString(
              java.security.MessageDigest.getInstance("SHA-256").digest(jpeg),
              Base64.NO_WRAP | Base64.URL_SAFE);
      File folder = new File(getContext().getFilesDir(), "sonora-covers");
      if (!folder.isDirectory() && !folder.mkdirs()) return;
      File file = new File(folder, hash + ".jpg");
      if (!file.exists()) {
        android.util.AtomicFile cached = new android.util.AtomicFile(file);
        FileOutputStream stream = cached.startWrite();
        try {
          stream.write(jpeg);
          cached.finishWrite(stream);
        } catch (IOException e) {
          cached.failWrite(stream);
          throw e;
        }
      }
      track.put("coverFile", file.getAbsolutePath());
    } catch (IOException | java.security.NoSuchAlgorithmException ignored) {
      // An unavailable thumbnail must not discard an otherwise playable track.
    } finally {
      image.recycle();
    }
  }

  private Uri artworkUri(String encoded) {
    try {
      byte[] data = Base64.decode(encoded.substring(encoded.indexOf(',') + 1), Base64.DEFAULT);
      String hash =
          android.util.Base64.encodeToString(
              java.security.MessageDigest.getInstance("SHA-256").digest(data),
              Base64.URL_SAFE | Base64.NO_WRAP);
      java.io.File file = new java.io.File(getContext().getCacheDir(), "cover-" + hash + ".img");
      if (!file.exists())
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
          out.write(data);
        }
      return Uri.fromFile(file);
    } catch (Exception e) {
      return null;
    }
  }

  List<MediaItem> items(JSArray tracks) throws JSONException {
    List<MediaItem> list = new ArrayList<>();
    for (int i = 0; i < tracks.length(); i++) {
      JSONObject t = tracks.getJSONObject(i);
      String id = t.getString("id");
      MediaMetadata.Builder meta =
          new MediaMetadata.Builder()
              .setTitle(t.optString("title"))
              .setArtist(t.optString("artist"))
              .setAlbumTitle(t.optString("album"));
      String cover = t.optString("cover");
      if (cover.startsWith("data:") && cover.contains(",")) meta.setArtworkUri(artworkUri(cover));
      else if (!t.optString("coverFile").isEmpty()) {
        File file = new File(t.optString("coverFile"));
        if (new File(getContext().getFilesDir(), "sonora-covers").equals(file.getParentFile()))
          meta.setArtworkUri(Uri.fromFile(file));
      }
      list.add(
          new MediaItem.Builder().setMediaId(id).setUri(id).setMediaMetadata(meta.build()).build());
    }
    return list;
  }

  @PluginMethod
  public void play(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              if (controller == null)
                controller =
                    new MediaController.Builder(
                            getContext(),
                            new SessionToken(
                                getContext(),
                                new ComponentName(getContext(), PlaybackService.class)))
                        .buildAsync();
              controller.addListener(
                  () -> {
                    try {
                      controller.get();
                      if (PlaybackService.active == null)
                        throw new IllegalStateException("Servicio no disponible");
                      Player p = PlaybackService.active.player;
                      if (PlaybackService.active != null)
                        PlaybackService.active.fadeSeconds = call.getInt("fade", 0);
                      p.setMediaItems(
                          items(call.getArray("tracks")),
                          call.getInt("index", 0),
                          (long) (call.getDouble("position", 0.0) * 1000));
                      p.setRepeatMode(
                          call.getInt("repeat", 0) == 2
                              ? Player.REPEAT_MODE_ONE
                              : call.getInt("repeat", 0) == 1
                                  ? Player.REPEAT_MODE_ALL
                                  : Player.REPEAT_MODE_OFF);
                      p.prepare();
                      p.setPlaybackSpeed(call.getDouble("rate", 1.0).floatValue());
                      p.play();
                      new Handler(Looper.getMainLooper())
                          .postDelayed(
                              () -> {
                                if (PlaybackService.active != null)
                                  PlaybackService.active.bands(call.getArray("bands"));
                              },
                              500);
                      call.resolve();
                    } catch (Exception e) {
                      call.reject("Error de reproducción", e);
                    }
                  },
                  ContextCompat.getMainExecutor(getContext()));
            });
  }

  @PluginMethod
  public void control(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              PlaybackService s = PlaybackService.active;
              if (s == null) {
                call.resolve();
                return;
              }
              double v = call.getDouble("value", 0.0);
              try {
                switch (call.getString("action", "")) {
                  case "resume":
                    s.player.play();
                    break;
                  case "pause":
                    s.player.pause();
                    break;
                  case "seek":
                    s.player.seekTo((long) (1000 * v));
                    break;
                  case "speed":
                    s.player.setPlaybackSpeed((float) v);
                    break;
                  case "fade":
                    s.fadeSeconds = (int) v;
                    break;
                  case "eq":
                    s.bands(call.getArray("bands"));
                    break;
                  case "clearQueue":
                    s.player.clearMediaItems();
                    break;
                  case "queue":
                    s.player.setMediaItems(
                        items(call.getArray("tracks")),
                        call.getInt("index", 0),
                        (long) (call.getDouble("position", 0.0) * 1000));
                    int r = call.getInt("repeat", 0);
                    s.player.setRepeatMode(
                        r == 2
                            ? Player.REPEAT_MODE_ONE
                            : r == 1 ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF);
                    s.player.prepare();
                    break;
                  case "sleep":
                    s.handler.removeCallbacks(s.stopTimer);
                    s.endSleep = call.getBoolean("end", false);
                    if (v > 0) s.handler.postDelayed(s.stopTimer, (long) (60000 * v));
                    break;
                }
                call.resolve();
              } catch (Exception e) {
                call.reject("Error en el reproductor", e);
              }
            });
  }

  @PluginMethod
  public void totals(PluginCall call) {
    JSObject totals = new JSObject();
    for (Map.Entry<String, ?> e :
        getContext().getSharedPreferences("listenTotals", 0).getAll().entrySet())
      totals.put(e.getKey(), e.getValue());
    call.resolve(totals);
  }

  @PluginMethod
  public void status(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              JSObject result = new JSObject();
              PlaybackService s = PlaybackService.active;
              if (s != null && s.player.getCurrentMediaItem() != null) {
                result.put("id", s.player.getCurrentMediaItem().mediaId);
                result.put("playing", s.player.isPlaying());
                result.put("position", s.player.getCurrentPosition() / 1000.0);
              }
              call.resolve(result);
            });
  }

  Uri audioUri(PluginCall call) {
    Uri uri = Uri.parse(call.getString("id", ""));
    if (!"content".equals(uri.getScheme())
        || (!"media".equals(uri.getAuthority())
            && !android.provider.DocumentsContract.isDocumentUri(getContext(), uri)))
      throw new IllegalArgumentException("URI no válida");
    return uri;
  }

  @PluginMethod
  public void shareFile(PluginCall call) {
    io.execute(
        () -> {
          try {
            Uri uri = audioUri(call);
            java.io.File dir = new java.io.File(getContext().getCacheDir(), "shared-audio");
            if (!dir.isDirectory() && !dir.mkdirs())
              throw new java.io.IOException("Caché no disponible");
            java.io.File[] previous = dir.listFiles();
            if (previous != null)
              for (java.io.File file : previous)
                if (System.currentTimeMillis() - file.lastModified() > 86400000L) file.delete();
            String name = new java.io.File(call.getString("name", "audio.mp3")).getName();
            java.io.File file = java.io.File.createTempFile("sonora-", "-" + name, dir);
            try (java.io.InputStream in = getContext().getContentResolver().openInputStream(uri);
                java.io.OutputStream out = new java.io.FileOutputStream(file)) {
              byte[] buf = new byte[65536];
              int read;
              while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
            }
            call.resolve(new JSObject().put("uri", Uri.fromFile(file).toString()));
          } catch (Exception e) {
            call.reject("Error al preparar el archivo", e);
          }
        });
  }

  @PluginMethod
  public void remove(PluginCall call) {
    if (Build.VERSION.SDK_INT <= 28
        && getPermissionState("legacyWrite") != PermissionState.GRANTED) {
      requestPermissionForAlias("legacyWrite", call, "allowRemoval");
      return;
    }
    removeFile(call);
  }

  @PermissionCallback
  private void allowRemoval(PluginCall call) {
    if (getPermissionState("legacyWrite") == PermissionState.GRANTED) removeFile(call);
    else call.reject("Permiso de eliminación denegado");
  }

  private void removeFile(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              try {
                Uri uri = audioUri(call);
                PendingIntent prompt;
                if (android.provider.DocumentsContract.isDocumentUri(getContext(), uri)) {
                  if (!android.provider.DocumentsContract.deleteDocument(
                      getContext().getContentResolver(), uri))
                    throw new java.io.IOException("No se eliminó");
                  call.resolve();
                  return;
                }
                if (Build.VERSION.SDK_INT >= 30)
                  prompt =
                      MediaStore.createDeleteRequest(
                          getContext().getContentResolver(), Collections.singleton(uri));
                else {
                  try {
                    getContext().getContentResolver().delete(uri, null, null);
                    call.resolve();
                    return;
                  } catch (SecurityException e) {
                    if (Build.VERSION.SDK_INT >= 29 && e instanceof RecoverableSecurityException)
                      prompt = ((RecoverableSecurityException) e).getUserAction().getActionIntent();
                    else throw e;
                  }
                }
                pendingUri = uri;
                pendingDelete = call;
                consent.launch(new IntentSenderRequest.Builder(prompt.getIntentSender()).build());
              } catch (Exception e) {
                call.reject("No se pudo eliminar el archivo", e);
              }
            });
  }
}
