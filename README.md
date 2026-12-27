# Sonora 2.0

Reproductor local para Android 11 o superior con el identificador `com.sonora.player`. El APK nativo usa Kotlin, Compose Material 3, Media3, Room, DataStore y Glance. La reproducción y la biblioteca funcionan sin conexión. Se consulta LRCLIB al enviar una búsqueda en **Letras → Buscar letra** o iniciar **Sin letra → Buscar faltantes**. Se envían el título y el artista indicados. La letra elegida se guarda en el dispositivo. El proyecto Gradle está en [android](android). La versión web anterior sigue disponible para consultar y exportar datos.

Además, la búsqueda de carátulas solo se inicia desde el editor mediante iTunes y requiere confirmación antes de modificar el archivo. Sonora incluye control por voz, despertador musical con volumen gradual, modo carro, botones personalizables y soporte para Android Auto.

## Antes de instalar

Exporta un respaldo JSON desde la versión anterior **antes de desinstalarla**. El APK usa la firma debug automática de Android. Cada runner nuevo puede generar una clave distinta. Si el certificado difiere, Android exige desinstalar la aplicación anterior y se pierden los datos privados que no hayas guardado. La música en el almacenamiento compartido y el respaldo deben conservarse por separado. No se configura firma persistente ni se necesitan secretos en GitHub.

Concede acceso a audio y espera al primer escaneo. En **Ajustes → Importar JSON, TXT, M3U o M3U8**, selecciona el respaldo y revisa las coincidencias antes de confirmar. Las pistas ausentes o ambiguas quedan fuera de esa importación. Se admiten el JSON 1 de Capacitor y el JSON 2 nativo. El importador conserva las ediciones heredadas para revisión en el editor y no reescribe archivos en segundo plano al restaurar. No hay traspaso automático desde IndexedDB. El respaldo no contiene archivos musicales.

## Construcción nativa

Abre `android/` en Android Studio o usa JDK 21 y configura `ANDROID_HOME` con la plataforma 35 y Build Tools 35.0.0. En Linux ejecuta

```sh
cd android
./gradlew :domain:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

El instalador queda en `android/app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions publica el artefacto **Sonora-APK** con su SHA-256. No se necesita Node para Android.

Para ejecutar las pruebas de Android en un emulador vacío, inicia el workflow manual de GitHub Actions o usa `./gradlew :app:connectedDebugAndroidTest`. Una prueba crea un MP3 sintético en Music/SonoraTest, cambia etiquetas y nombre, comprueba el resultado con MediaMetadataRetriever, valida la búsqueda de letras y retira ese archivo. La segunda reproduce una cola de 925 entradas con archivos repetidos, activa y desactiva Aleatorio, cambia el orden y quita una pista futura. Comprueba que la entrada activa y su posición se mantienen y que la reproducción sigue avanzando. Usa un emulador sin datos personales.

## Uso

- Mantén pulsada una canción para seleccionar varias. Desliza la barra de acciones para acceder a la cola, las playlists, la edición, las carátulas y la eliminación. Android pide permiso una vez por lote de archivos. Los cambios de etiquetas personales se guardan en Room. Los archivos en uso se omiten y se detallan al terminar.
- En **Ajustes → Organizar nombres y etiquetas**, revisa las propuestas antes de aplicarlas. Una propuesta dudosa empieza sin seleccionar. Si hay nombres en conflicto, cambia uno de ellos o rechaza la propuesta. **Historial de renombrados** permite deshacer los cambios registrados del organizador si el nombre y las etiquetas siguen coincidiendo.
- En **Letras → Sincronizar**, pulsa una línea para seleccionarla y ajusta su tiempo en pasos de 0,1 s. El marcador circular identifica las líneas pendientes. Si activas el marcado con volumen, los botones físicos marcan líneas hasta que salgas de la sincronización o desactives esa opción.
- En **Ajustes → Respaldo automático**, elige una carpeta y una frecuencia. Android programa el trabajo según la disponibilidad del dispositivo. Tras verificar una copia JSON, Sonora conserva las cinco más recientes con el patrón de nombres automático. Los permisos de carpeta y el historial local de renombrados no se transfieren en el JSON.
- Los audios de más de diez minutos conservan su posición, velocidad y marcas por canción. La migración automática de Room de 1 a 2 añade `Personal.lastPosition` en milisegundos y la tabla `RenameHistory`; las migraciones 4 a 5 y 5 a 6 añaden `Personal.velocidad`, `trimStart`, `trimEnd`, `Bookmark`, `Waveform` y `DeviceEq`.
- En el reproductor, la barra de progreso dibuja una forma de onda decodificada una sola vez y guardada en caché por archivo. Cualquier canción permite recortar su inicio y su final; los audios largos muestran además el listado de marcas. El ecualizador guarda ajustes por salida de audio (audífonos, parlante o carro) y los aplica al cambiar de dispositivo. El botón de audífonos reanuda la sesión guardada y el aleatorio inteligente prioriza canciones poco escuchadas u olvidadas.
- En Ajustes puedes cambiar el filtro inicial de 30 segundos, incluir y excluir carpetas y autorizar una carpeta de letras. Separa rutas con punto y coma. Los archivos LRC o TXT deben compartir el nombre base de la canción. Las letras editadas en Sonora tienen prioridad y se pueden exportar.
- Abre el menú de una canción para editar el archivo, ocultarlo, asignarle etiquetas o enviarlo a una lista. Android pide autorización de escritura. El título interno y el nombre del archivo son independientes. Si la pista está en uso, conserva Sonora abierta y cambia de pista para completar la edición pendiente. La solicitud pendiente se pierde si Android termina el proceso.
- La escritura usa TagLib sobre una copia privada. Requiere espacio para dos copias temporales y un proveedor que permita escritura. Una copia de recuperación pendiente se ofrece en el editor. Conserva un respaldo independiente de tu música, especialmente antes de editar formatos o tarjetas SD que no hayas probado.
- En la cola, desliza hacia la derecha para priorizar, a la izquierda para quitar y usa la manija para reordenar. Los efectos nativos, Bluetooth y las transiciones dependen del dispositivo y del formato.
- El detector compara título y artista, y permite comprobar duplicados exactos mediante SHA-256. No borra automáticamente.

- En **Ajustes → Botones del reproductor** elige qué accesos aparecen bajo los controles del reproductor y su orden: ecualizador, temporizador, letras, compartir, cola, control por voz, modo carro y despertador.
- En el editor de una canción, **Buscar carátula en internet** solo consulta iTunes cuando pulsas **Buscar** y envía el título y el artista indicados. Muestra candidatos y una vista previa; la carátula elegida no modifica el archivo hasta confirmar **Usar carátula** y autorizar la escritura de Android al guardar los cambios. Se validan imágenes JPEG o PNG de hasta 8 MB.
- **Ajustes → Despertador** programa una alarma diaria que reproduce tus favoritas (o toda la biblioteca si no hay favoritas) en aleatorio con volumen gradual configurable. Usa alarma exacta cuando Android lo permite, se reprograma tras reiniciar el dispositivo y permite una prueba inmediata.
- **Ajustes → Control por voz** usa el reconocimiento de voz de Android o un comando escrito para reproducir canciones de la biblioteca por título, artista o álbum, pausar, continuar, cambiar de pista o activar el aleatorio. La coincidencia se hace sin conexión sobre tus canciones.
- **Ajustes → Modo carro** abre controles grandes de alta visibilidad con reproducción, pista anterior y siguiente, saltos de ±15 s, biblioteca, voz y cola, manteniendo la pantalla encendida mientras está activo.
- Android Auto está disponible mediante un servicio de biblioteca Media3 con categorías de canciones, álbumes, artistas, listas y favoritas, además de búsqueda en la biblioteca local.

## Estructura

`android/domain` contiene las reglas de cola, nombres, filtros y LRC. `android/app` reúne las capas `data`, `player`, `ui`, `util` y `widget`. El servicio mantiene la sesión y las entradas de la cola. Room conserva los metadatos, relaciones, historial, índice FTS y estado de reproducción. DataStore conserva preferencias. Los esquemas versionados están en `android/app/schemas`.

Para la web anterior, usa Node 20.19 o posterior, `npm ci`, `npm test` y `npm run dev` desde la raíz. Los archivos de integración Capacitor retirados están en `legacy/android` como referencia histórica.
