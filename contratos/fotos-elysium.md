# Fotos de Argeus al PC, con Elysium (contrato «fotos» v1)

Argeus no habla con el PC. Le pasa a Elysium Móvil las fotos que ya están en la galería (`Pictures/Argeus`, y `Pictures/Iridia` en las de antes del cambio de nombre) y Elysium las sube al PC enlazado cuando puede. Argeus no copia archivos ni da permisos: Elysium lee las URI `content://media` con su propio permiso de fotos.

- Sin Elysium instalado, Argeus no enseña nada del PC.
- El envío automático (Ajustes › «Mandar al PC») va **apagado** de serie. La primera vez que se guarda una foto con Elysium instalado, se ofrece activarlo una sola vez.
- Cada foto tiene su botón «Mandar al PC». Si la foto no está en la galería, primero se guarda.
- Nunca viaja la ubicación.

## Argeus → Elysium: `com.nocheconfy.elysium.FOTOS`

Es un broadcast explícito al paquete `com.nocheconfy.elysium`, con `FLAG_INCLUDE_STOPPED_PACKAGES`.

| Extra | Valor |
|---|---|
| `version` | `1` |
| `quien` | `PendingIntent.getBroadcast(…, FLAG_IMMUTABLE)` de Argeus. Elysium mira `creatorPackage == com.nocheconfy.argeus` |
| `motivo` | `auto` (al guardar, con el envío encendido) o `elegidas` (botón de la foto) |
| `fotos` | Array JSON con 50 filas como mucho y 64 KB como mucho |

Cada fila lleva siempre estos campos:

- `id`: el nombre del archivo, de 64 caracteres como mucho.
- `uri`: `content://media/external/images/media/<ID>`.
- `nombre`, `tomada` (ms), `tipo` (MIME) y `bytes`.

Los campos opcionales solo van si se saben, nunca vacíos:

- `ancho`, `alto`;
- `camara`: el móvil;
- `pelicula`: si no es la natural;
- `toma`: el UUID de la toma en Argeus;
- `pareja`: el JPEG apunta a su DNG y el DNG a su JPEG, solo dentro de la carpeta de la foto (`Pictures/Argeus/`, o `Pictures/Iridia/` en las de antes);
- `collage: true`, solo en los collages, que no llevan pareja.

La foto va primero y su pareja después.

## Elysium → Argeus: `com.nocheconfy.elysium.FOTOS_ESTADO`

Llega al receptor `com.nocheconfy.argeus.integracion.ReceptorFotosElysium`. Argeus solo le cree si el `creatorPackage` del PendingIntent `quien` es `com.nocheconfy.elysium`.

| Extra | Valor |
|---|---|
| `quien` | PendingIntent creado por Elysium |
| `estados` | `[{id, estado, cuando}]` |
| `pc` | JSON del PC enlazado (opcional) |

| Estado | Lo que dice Argeus | Arreglo |
|---|---|---|
| `en_cola` | Se mandará al PC | |
| `subiendo` | Mandando al PC… | |
| `en_el_pc` | En el PC | Si se vuelve a pulsar, va otra vez con `elegidas`: Elysium la repone si se borró del PC, o no manda nada si sigue allí |
| `sin_pc` | Enlaza Elysium con tu PC | «Abrir Elysium» → `elysium.pantalla = enlazar` |
| `sin_permiso` | Elysium necesita permiso para tus fotos | «Abrir Elysium» → `elysium.pantalla = fotos` |
| `sin_sitio` | Tu PC está lleno | |
| `no_esta` | (nada) | |
| `grande` | Demasiado grande para mandarla | |
| `rechazada` | No se ha podido mandar | |

Las filas sin `id` o con un estado desconocido se saltan. Lo que se ve en la foto sigue al archivo principal, el JPEG o el collage, no al DNG.

Para abrir Elysium, Argeus usa su intent de inicio con el extra `elysium.pantalla` y las flags `NEW_TASK | CLEAR_TOP | SINGLE_TOP`. Hace falta `<queries><package android:name="com.nocheconfy.elysium"/></queries>`.

## Elysium Móvil → PC (lo decide Elysium)

- El PC nunca abre conexiones al móvil: el móvil pregunta.
- Rutas, autenticadas con la clave del enlace:
  - `/movil/fotos/tiene`, `subir`, `lista`, `miniatura`;
  - `/movil/fotos/pedidas` (`GET`).
- Cifrado: AES-256-GCM. La clave sale de HKDF-SHA256 sobre la clave del enlace, con `info=elysium-fotos-v1`. El nonce, de 12 bytes, va en `x-elysium-nonce`.
- En el PC, las fotos se guardan en `Imágenes\Iridia\AAAA\MM` (si la carpeta cambia de nombre, lo decide Elysium PC).
- Si se borra una foto en esa carpeta, `tiene` deja de contarla, y el móvil puede volver a mandarla.

## El cambio de Iridia a Argeus

Iridia (`com.nocheconfy.iridia`) pasa a ser Argeus (`com.nocheconfy.argeus`), con la misma clave. El contrato de fotos no cambia: las acciones son las de Elysium (`FOTOS`, `FOTOS_ESTADO`, `QUIEN`) y Argeus no usa ninguna acción `com.nocheconfy.iridia.*`.

- **Quién manda:** el `creatorPackage` del `quien` es `com.nocheconfy.argeus`. Mientras dura el cambio, Elysium acepta los dos paquetes y contesta al que le ha escrito.
- **Los ids** siguen siendo nombres de archivo. Las fotos nuevas son `Argeus_<ms>.jpg` / `.dng` y `Argeus_collage_<ms>.jpg`, en `Pictures/Argeus/`. Las de antes siguen siendo `Iridia_…`, en `Pictures/Iridia/`.
- **Los estados** que Iridia tenía (`elysium_fotos.xml`) pasan tal cual a Argeus con la mudanza.
- **El puente** (Iridia 0.4.1-puente, versionCode 6, «Argeus (antes)») apaga su receptor `ReceptorFotosElysium` al mudarse.

### `com.nocheconfy.elysium.MUDANZA_HECHA`

Argeus lo manda una sola vez, cuando ya tiene todos los datos en su sitio y comprobados. Es un broadcast explícito al paquete `com.nocheconfy.elysium`, con `FLAG_INCLUDE_STOPPED_PACKAGES`.

| Extra | Valor |
|---|---|
| `de` | `com.nocheconfy.iridia` |
| `a` | `com.nocheconfy.argeus` |
| `quien` | `PendingIntent.getBroadcast(…, FLAG_IMMUTABLE)` de Argeus (`creatorPackage == com.nocheconfy.argeus`) |
| `version` | `1` |

Si Elysium abre Argeus con el extra `elysium.mudanza = "1"`, Argeus trae los datos, los comprueba, manda `MUDANZA_HECHA` y se cierra para volver a Elysium, sin ofrecer quitar Iridia: eso lo hace Elysium. Si algo falla, Argeus enseña el error, no manda nada y se queda abierta.
