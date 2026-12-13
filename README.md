# Reporte Basura

App Android mínima para reportar **basura fuera del contenedor**: sacás una foto, la app guarda dónde la sacaste (dirección + coordenadas GPS) y la manda por WhatsApp a un número configurado, con el mensaje
«Basura fuera del contenedor en _Calle Ejemplo 1234, Barrio, Montevideo_».

## Demo

**▶ [Descargar la demo (APK) y ver el Release](https://github.com/Gurizzo/Reporte-basura/releases/latest)**

<p align="center"><img src="docs/demo.gif" alt="Demo: sacar una foto, ver la dirección y enviarla por WhatsApp (simulado)" width="300"></p>

El GIF está grabado en un teléfono real con la **variante demo** («Basura Demo»), que se instala aparte de la app normal y simula todo lo sensible:

- **Cámara simulada**: en lugar de abrir la cámara dibuja una vereda con un contenedor desbordado y la guarda como foto.
- **Ubicación simulada**: la APK demo **no pide el permiso de ubicación** (el único que tiene es el de Internet, para el aviso de versión nueva); las direcciones y coordenadas son inventadas («Calle Ejemplo 1234, Barrio Demo»). «Ver en el mapa» no abre nada.
- **WhatsApp simulado**: una pantalla parecida a un chat, con un número inventado (+598 99 000 000). No abre WhatsApp ni manda ningún mensaje.

El resto (galería, filtros, selección múltiple, cola de envío, borrado a los 2 días) es el código real de la app.

## Qué hace

- **Sacar foto**: abre la cámara del teléfono y guarda la foto comprimida (lado mayor 1600 px, JPEG 80, ~200–400 KB).
- **Ubicación**: siempre la del **momento de la foto**, nunca una anterior. GPS y red con `LocationManager` (sin Google Play Services), en este orden:
  1. GPS del teléfono, si la posición es de ±15 s de la captura y tiene hasta 50 m de error.
  2. La ubicación que grabó la cámara en la foto (EXIF), si la hora del GPS coincide con la de la foto.
  3. Si no hay ninguna de las dos, espera el GPS hasta 25 s (conviene dejar la app abierta hasta que aparezca la dirección).
  4. Si tampoco llega, la foto queda **«⚠ Sin dirección»** para escribirla a mano.

  Cuando la ubicación es dudosa (poca precisión, EXIF sin hora, una posición que llegó más de 15 s después de la foto, o una cámara que no grabó la hora y estuvo abierta más de 15 s) se usa, pero marcada **«⚠ Revisá la dirección»** hasta que la corrijas o la guardes.
- **Dirección**: geocodificación inversa con `android.location.Geocoder` («Calle 1234, Barrio, Ciudad»). Si no hay red, se guardan las coordenadas y la dirección se busca de nuevo al volver a abrir la app.
- **Corregir la dirección a mano**: al guardarla, el texto se busca con el servicio de geocodificación del teléfono (en la mayoría, el de Google, por internet), que recibe el texto y la zona aproximada de la foto (un recuadro de unos 10 km, para que no traiga calles homónimas de otra ciudad). Solo se acepta un resultado con la misma calle y número, o la misma esquina, en Uruguay y a menos de 10 km de la foto (si la foto no tiene ubicación, hay que escribir también la ciudad); el enlace y el mapa pasan a ese lugar. Si no hay un resultado seguro o no hay red, el enlace busca el texto que escribiste. Si borrás la dirección, la foto vuelve a su ubicación original, marcada para revisar.
- **Galería** con filtro *Todas / Pendientes / Enviadas*. Cada foto muestra **«Pendiente de reportar»** o **«Enviado»**.
- **Se guardan solo 2 días**: cada foto y su registro se borran solos 48 h después de sacarla, **estén enviadas o pendientes** (un reporte de hace más de 2 días ya no sirve y así el teléfono no acumula fotos con ubicación). La limpieza corre al abrir/volver a la app y cada hora mientras está abierta (sin WorkManager ni servicios en segundo plano). Nunca se borra una foto que se está enviando en ese momento. En la galería aparece «Se borra en X h» cuando faltan menos de 12 h, y en el detalle la fecha exacta.
- **Envío múltiple**: mantené apretada una foto para seleccionar varias (o *Seleccionar todas*), tocá **Enviar**: se manda **una foto por mensaje**, cada una con su dirección, de la más vieja a la más nueva. Al volver de WhatsApp queda marcada como enviada y pregunta si seguir (con «No se envió» para deshacer). Menú ⋮ → *Enviar todas las pendientes*.
- **Confirmación antes de enviar**: si alguna foto no tiene dirección, todavía la está buscando o la tiene sin revisar, la app avisa cuántas son y por qué, y deja revisarlas o enviar igual. Si están todas bien, no pregunta.
- **Detalle** de cada foto: enviar, marcar enviada/pendiente, editar dirección, buscar la dirección de nuevo, ver en el mapa, borrar.
- **Ajustes**: número destino, por defecto **+598 92 250 260** (se guarda normalizado como `59892250260`; si se deja vacío vuelve a ese). Acepta `099 123 456`, `99123456`, `+598 99 123 456`; los números uruguayos se pasan solos a +598), texto del mensaje con `{direccion}`, enlace a Google Maps opcional y elección entre WhatsApp / WhatsApp Business.

- **Aviso de versión nueva**: al abrir la app, como mucho una vez por día, consulta los Releases de este repo en GitHub. Si hay una versión mayor para la misma variante (normal o demo), muestra una franja con «Ver descarga» y «Ahora no». Nunca descarga ni instala sola. No manda fotos, direcciones, ubicación ni identificadores (GitHub ve la dirección IP, como cualquier página web). Sin conexión no pasa nada.
- **Acerca de** (menú ⋮): versión instalada, autor, qué pasa con tus datos y enlaces al código y al portfolio.

## Limitación de WhatsApp (importante)

WhatsApp **no tiene una forma oficial** de mandar una foto directo a un número:

- Los enlaces `wa.me/<número>?text=...` abren el chat correcto pero **no admiten adjuntos**.
- Por eso la app usa `Intent.ACTION_SEND` dirigido al paquete `com.whatsapp` (o `com.whatsapp.w4b`), con la foto (`EXTRA_STREAM`, por un `content://` con permiso temporal), el texto como pie de foto (`EXTRA_TEXT`) y el extra **no documentado** `jid = <número>@s.whatsapp.net`.
- En la mayoría de las versiones eso abre directamente el chat con ese número y la foto lista para mandar (hay que tocar ➤ enviar: ninguna app puede mandar mensajes de WhatsApp sola). Si WhatsApp ignora el `jid` (algunas versiones, o si el número no está agendado / no usa WhatsApp), aparece la lista de chats y elegís el destino a mano; la foto y el texto ya van cargados. **Conviene agendar el número destino.**
- WhatsApp no le avisa a la app si el mensaje se mandó o se canceló; por eso al volver se marca como «Enviado» y se ofrece deshacer.
- Sin WhatsApp instalado se abre el selector de compartir de Android.

## Por qué es tan liviana

| Decisión | Motivo |
|---|---|
| Kotlin + **Views del sistema** (sin Compose, sin AppCompat ni ninguna librería androidx) | Compose suma ~1–2 MB aun con R8; AppCompat/Material ~1 MB. Con `android.app.Activity`, `GridView` y el tema Material del sistema la app pesa decenas de KB. |
| Estilo **Material 3 hecho a mano** | Paleta M3 (verde) con modo claro y oscuro automático, `Toolbar` del sistema, chips de filtro, tarjetas y botones redondeados con `shape`/`ripple` en XML: el look de Material 3 sin la librería de Material Components (~1 MB). |
| Ícono **vectorial adaptativo** | Contenedor de Montevideo desbordado dibujado en `VectorDrawable` (fondo + frente + monocromo): unos pocos KB, sin PNG por densidad. |
| Cámara por `ACTION_IMAGE_CAPTURE` | Usa la app de cámara del teléfono: no hace falta CameraX ni el permiso `CAMERA`. |
| `LocationManager` + `Geocoder` | Sin Google Play Services (funciona también en teléfonos sin Google). |
| `FotoProvider` propio (40 líneas) | Reemplaza a `androidx.core.content.FileProvider`. |
| JSON (`org.json` + `AtomicFile`) | Sin Room ni SQLite: son pocos registros. |
| R8 (`isMinifyEnabled`) + `isShrinkResources` | Recorta la librería estándar de Kotlin y los recursos sin uso. |
| Internet solo para el aviso de versión | Una consulta por día a la lista pública de Releases, con `HttpURLConnection` y sin librerías. Se lee la lista y no `releases/latest` porque el último Release puede ser el de la otra variante (hoy `latest` es `v1.1-demo`). Solo HTTPS, sin seguir redirecciones, con un tope de 15 s y de 512 KB; el enlace se arma con la etiqueta validada, no con el que manda la respuesta. La geocodificación la hace el servicio del sistema. |

Resultado: **APK release de ~85 KB** (v1.3; la v1.1 pesaba ~59 KB). Requisitos: Android 7.0 (API 24) o superior.

## Compilar (Windows)

### 1. Herramientas (gratis)

- **JDK 17 o superior**.
- **Android SDK** sin Android Studio (alcanza con las *command-line tools*):
  1. Bajá «Command line tools only» para Windows de <https://developer.android.com/studio#command-line-tools-only>.
  2. Descomprimí para que quede `C:\Users\<usuario>\AppData\Local\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat`.
  3. En PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
```

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-35" "build-tools;35.0.0" "platform-tools"
```

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --licenses
```

  4. Creá `local.properties` en la raíz del proyecto (no va a git) con:
     `sdk.dir=C\:\\Users\\<usuario>\\AppData\\Local\\Android\\Sdk`

  (Alternativa: instalar Android Studio, que trae todo.)

### 2. Generar la APK

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
```

```powershell
.\gradlew.bat assembleNormalRelease
```

La APK queda en `app\build\outputs\apk\normal\release\app-normal-release.apk`.
Para la variante demo: `.\gradlew.bat assembleDemoRelease` → `app\build\outputs\apk\demo\release\app-demo-release.apk` (paquete `uy.reportebasura.demo`, se instala al lado de la normal).
Pruebas unitarias: `.\gradlew.bat testNormalDebugUnitTest`. Las variantes *debug* se instalan como «Basura (prueba)» (paquete terminado en `.debug`), aparte de la app real y de sus reportes.
La primera vez Gradle baja sus dependencias (unos minutos).

**Firma**: si no existe `keystore.properties`, el release se firma con la llave de *debug* de la PC (sirve para instalar, no para Google Play). Para una llave propia:

```powershell
keytool -genkeypair -v -keystore reporte-basura.jks -alias reporte -keyalg RSA -keysize 2048 -validity 10000
```

y creá `keystore.properties` (no va a git) con `storeFile=reporte-basura.jks`, `storePassword=...`, `keyAlias=reporte`, `keyPassword=...`. Guardá una copia de la llave: sin ella no se pueden instalar actualizaciones encima. Si cambiás de llave, hay que desinstalar la versión anterior (se pierden las fotos guardadas).

## Instalar en el teléfono

- **Por cable**: activá *Opciones de desarrollador → Depuración USB*, conectá el teléfono y:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\normal\release\app-normal-release.apk
```

- **Sin cable**: pasá el `.apk` al teléfono (Drive, WhatsApp a vos mismo, USB), abrilo y permití «Instalar apps desconocidas» para esa app.

## Primer uso

1. El número destino viene configurado (+598 92 250 260). Para cambiarlo: ⋮ → **Ajustes**.
2. Tocá **Sacar foto**, aceptá el permiso de ubicación y sacá la foto.
3. Tocá la foto → **Enviar por WhatsApp**, o seleccioná varias y **Enviar**.

## Estructura

```
app/src/main/java/uy/reportebasura/
  MainActivity.kt    galería, cámara, espera de GPS, cola de envío
  FotoActivity.kt    detalle de una foto
  AjustesActivity.kt número, mensaje, app de WhatsApp
  AcercaActivity.kt  versión, autor, datos y enlaces
  Actualizaciones.kt, AvisoVersion.kt  consulta de versión nueva y franja de aviso
  ControlEnvio.kt    cuándo pedir confirmación antes de enviar
  Reporte.kt         modelo de un reporte, corrección de la dirección y JSON de cada registro
  EleccionUbicacion.kt  qué ubicación le toca a cada foto (GPS, EXIF, espera) y fechas del EXIF
  BusquedaDireccion.kt  qué resultado del geocodificador vale para una dirección escrita
  EnlaceMapa.kt      enlaces al mapa por coordenadas o por texto
  Repo.kt            reportes.json en files/ (fotos en files/fotos, miniaturas en files/miniaturas) y borrado a los 2 días
  Imagenes.kt        compresión/rotación de fotos y caché de miniaturas
  Ubicacion.kt       LocationManager + Geocoder
  WhatsApp.kt        ajustes, armado del mensaje e intent de envío
  FotoProvider.kt    content:// para la cámara y WhatsApp
  Barra.kt, Cuadrado.kt  barra superior y celdas redondeadas
app/src/test/java/uy/reportebasura/
  pruebas JUnit de la elección de ubicación, la corrección de direcciones, el enlace y el JSON
app/src/normal/java/uy/reportebasura/
  Simulacion.kt      no simula nada (R8 borra las llamadas)
app/src/demo/
  AndroidManifest.xml          quita los permisos de ubicación
  java/uy/reportebasura/
    Simulacion.kt              direcciones/coordenadas inventadas y número de prueba
    CamaraDemoActivity.kt      cámara de mentira (escena dibujada)
    WhatsAppDemoActivity.kt    chat de mentira, no envía nada
```

Las fotos quedan en el almacenamiento privado de la app (no aparecen en la galería del teléfono), se borran solas a los 2 días (la limpieza corre al abrir la app y cada hora mientras está abierta: si no se abre, no se borran) y también si se desinstala la app.

## Versiones

- **Demo** (la app no cambia de versión): variantes `normal` y `demo`; la demo simula cámara, ubicación y WhatsApp. GIF y APK demo en el Release `v1.1-demo`.
- **1.3**: aviso de versión nueva, con el permiso de Internet (versionCode 5). Para que avise, cada Release lleva la etiqueta `vX.Y.Z` y su APK; la de la demo tiene «demo» en el nombre del archivo y puede ir en el mismo Release o en uno `vX.Y.Z-demo`.
- **1.2.1**: búsqueda de direcciones más exigente, más casos marcados para revisar, confirmación antes de enviar fotos con la ubicación dudosa y pantalla «Acerca de» (versionCode 4).
- **1.2**: la foto nunca toma la ubicación de una anterior; ubicación del EXIF validada por hora; avisos «Sin dirección» y «Revisá la dirección»; al corregir la dirección a mano, el enlace y el mapa pasan al lugar corregido. Primeras pruebas unitarias. Se instala encima de la 1.1 (versionCode 3).
- **1.1**: borrado automático a los 2 días, número destino por defecto +598 92 250 260, estilo Material 3 con modo oscuro, ícono nuevo (contenedor desbordado). Se instala encima de la 1.0 (misma firma, versionCode 2).
- **1.0**: primera versión.
