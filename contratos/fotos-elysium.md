# Fotos de Iridia al PC, con Elysium (contrato «fotos» v1)

Iridia no habla con el PC. Le pasa a Elysium Móvil las fotos que ya están en la galería (`Pictures/Iridia`) y Elysium las sube al PC enlazado cuando puede. Iridia no copia archivos ni da permisos: Elysium lee las URI `content://media` con su propio permiso de fotos.

- Sin Elysium instalado, Iridia no enseña nada del PC.
- El envío automático (Ajustes › «Mandar al PC») va **apagado** de serie. La primera vez que se guarda una foto con Elysium instalado, se ofrece activarlo una sola vez.
- Cada foto tiene su botón «Mandar al PC». Si la foto no está en la galería, primero se guarda.
- Nunca viaja la ubicación.

## Iridia → Elysium: `com.nocheconfy.elysium.FOTOS`

Es un broadcast explícito al paquete `com.nocheconfy.elysium`, con `FLAG_INCLUDE_STOPPED_PACKAGES`.

| Extra | Valor |
|---|---|
| `version` | `1` |
| `quien` | `PendingIntent.getBroadcast(…, FLAG_IMMUTABLE)` de Iridia. Elysium mira `creatorPackage == com.nocheconfy.iridia` |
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
- `toma`: el UUID de la toma en Iridia;
- `pareja`: el JPEG apunta a su DNG y el DNG a su JPEG, solo dentro de `Pictures/Iridia/`;
- `collage: true`, solo en los collages, que no llevan pareja.

La foto va primero y su pareja después.

## Elysium → Iridia: `com.nocheconfy.elysium.FOTOS_ESTADO`

Llega al receptor `com.nocheconfy.iridia.integracion.ReceptorFotosElysium`. Iridia solo le cree si el `creatorPackage` del PendingIntent `quien` es `com.nocheconfy.elysium`.

| Extra | Valor |
|---|---|
| `quien` | PendingIntent creado por Elysium |
| `estados` | `[{id, estado, cuando}]` |
| `pc` | JSON del PC enlazado (opcional) |

| Estado | Lo que dice Iridia | Arreglo |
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

Para abrir Elysium, Iridia usa su intent de inicio con el extra `elysium.pantalla` y las flags `NEW_TASK | CLEAR_TOP | SINGLE_TOP`. Hace falta `<queries><package android:name="com.nocheconfy.elysium"/></queries>`.

## Elysium Móvil → PC (lo decide Elysium)

- El PC nunca abre conexiones al móvil: el móvil pregunta.
- Rutas, autenticadas con la clave del enlace:
  - `/movil/fotos/tiene`, `subir`, `lista`, `miniatura`;
  - `/movil/fotos/pedidas` (`GET`).
- Cifrado: AES-256-GCM. La clave sale de HKDF-SHA256 sobre la clave del enlace, con `info=elysium-fotos-v1`. El nonce, de 12 bytes, va en `x-elysium-nonce`.
- En el PC, las fotos de Iridia se guardan en `Imágenes\Iridia\AAAA\MM`.
- Si se borra una foto en esa carpeta, `tiene` deja de contarla, y el móvil puede volver a mandarla.
