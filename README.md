# Sonora

Reproductor de música local para Android y navegadores modernos. La interfaz está en español. La web permite importar una carpeta y conserva una copia de los archivos en IndexedDB. Incluye tres pistas sintetizadas originales para probarla antes de importar música.

## Desarrollo web

Con Node 20.19 o posterior, ejecuta `npm ci`, `npm test` y `npm run dev`. Para probar la versión offline, ejecuta `npm run build` y `npx vite preview`. El service worker necesita HTTPS o localhost y una primera carga completa.

## Android

El proyecto Capacitor usa el identificador `com.sonora.player`, Java 21 y SDK 35. Configura `ANDROID_HOME`, ejecuta `npm run build`, `npm run android:prepare` y, desde `android/`, `./gradlew assembleDebug`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. El workflow de GitHub Actions lo adjunta como **Sonora-APK**.

MediaStore indexa la música accesible tras conceder el permiso. En Ajustes, **Elegir carpeta con archivos de letra** permite leer audio y archivos LRC hermanos mediante el selector de Android. Media3 mantiene la sesión multimedia y el audio cuando se cierra la vista. La eliminación pide confirmación en Sonora y, cuando Android lo requiere, consentimiento del sistema.

## Biblioteca y reproducción

Los cambios de etiquetas, favoritos y carátulas se guardan en la biblioteca. Un respaldo JSON conserva la organización, estadísticas, letras y ajustes. Las exportaciones de canciones y playlists utilizan UTF-8 y una línea por pista en formato `Artista - Título`. El respaldo requiere volver a disponer de los archivos de música al cambiar de dispositivo.

La letra local tiene prioridad. Para pistas sin letra guardada, Sonora consulta LRCLIB con los metadatos de la canción. El reproductor permite editar LRC, ajustar su desfase, cambiar la velocidad, programar un temporizador, gestionar la cola y ajustar cinco bandas de ecualización.

En Android, el botón Atrás cierra primero la hoja o el editor activo. Desde el reproductor expandido vuelve a la biblioteca. Desde la raíz minimiza Sonora y permite continuar la reproducción con la pantalla bloqueada.
