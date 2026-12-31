<p align="center"><img src="docs/media/icono.png" width="112" alt="Argeus"></p>

<h1 align="center">Argeus</h1>

<p align="center"><b>La cámara que te ayuda a encuadrar.</b><br>Mira lo que tienes delante, te marca dónde hay una buena foto y te guía hasta ella, con colores de película y cámaras de antes. Para Android, gratis y libre.</p>

<p align="center">
  <a href="https://futurekiddo.github.io/argeus/"><b>La web</b></a> ·
  <a href="https://github.com/FutureKiddo/argeus/releases/latest"><b>Descargar para Android</b></a>
</p>

<p align="center">
  <img src="docs/media/01-buscar-foto.webp" width="150" alt="Buscar foto: los mejores encuadres de la escena, cada uno con su nota">
  <img src="docs/media/02-encuadre.webp" width="150" alt="El encuadre elegido y el consejo para llegar a él">
  <img src="docs/media/03-camaras.webp" width="150" alt="El selector de cámaras de antes, cada una con su dibujo, su año y sus megapíxeles">
  <img src="docs/media/04-ajustes-camara.webp" width="150" alt="Los ajustes de una cámara de vídeo de los noventa">
  <img src="docs/media/05-pro.webp" width="150" alt="El modo Pro con el balance de blancos">
</p>

<p align="center"><sub>Las escenas de las capturas las dibuja la propia app: no son fotos de nadie.</sub></p>

Antes se llamaba Iridia. Su nombre viene de Argos, el gigante de cien ojos que lo veía todo.

## Qué hace

- **Lo que ves es lo que sale:** la foto sale entera, sin zoom ni enderezado a escondidas. Si eliges una proporción o un plano, se guarda justo la zona clara del visor.
- **Buscar foto:** marca los mejores encuadres de lo que ves, cada uno con su nota, y te dice hacia dónde mover el móvil. El encuadre elegido se queda pegado a la escena aunque te muevas despacio.
- **Nivel:** sigue al sensor del móvil, avisa si miras al suelo o al cielo y se puede calibrar. Si una foto sale torcida, el editor ofrece «Enderezar» con el ángulo que tenía el móvil.
- **En horizontal:** la foto sale en horizontal, y el encuadre, Buscar foto y la guía de pose ven a la gente de pie.
- **Películas y cámaras:** carretes y diecisiete cámaras de antes, cada una con su dibujo, su color, su grano, su flash y su marco, y efectos para todas: la fecha, un borde blanco, fugas de luz, un velo de sueño o polvo.
- **Guía de pose:** una foto de tu galería como guía; dispara sola cuando tu pose coincide.
- **Pro:** la luz, el blanco y el enfoque a mano.
- **Al PC:** manda tus fotos a tu ordenador con Elysium, por la Wi-Fi de casa.
- Todo pasa en el móvil y sin internet.

## Descargar

- **APK:** en [la última versión](https://github.com/FutureKiddo/argeus/releases/latest).
- **Tienda de Elysium:** en Elysium para Android o en Ágora, en el PC, busca Argeus y pulsa Instalar.
- **Si tenías Iridia:** con la Tienda de Elysium el cambio se hace solo. A mano, instala primero `Argeus-antes-0.4.1-puente.apk` encima de Iridia y luego `Argeus-0.6.0.apk`: al abrir Argeus se trae tus fotos, tus guías y tus ajustes, y después te ofrece quitar Iridia.

## Desarrollo

App de Android en Kotlin con Jetpack Compose, CameraX y ML Kit.

```bash
./gradlew testDebugUnitTest   # los tests
./gradlew assembleDebug       # una APK de pruebas
./gradlew assembleRelease     # APK release con rotación de firma
```

La APK release necesita `key.properties` (ignorado por Git) con la clave propia y `lineageFile`, que apunta a la cadena V3 desde el certificado anterior. Mantén el almacén y la cadena fuera del repositorio; el release falla si no puede firmar y verificar la rotación.

## Licencia

Código abierto bajo la [GPL-3.0](LICENSE). Es parte de la familia Elysium: [Elysium](https://futurekiddo.github.io/elysium/), [Elysium para Android](https://futurekiddo.github.io/elysium-movil/), [Apolus](https://futurekiddo.github.io/apolus/), [Glaux](https://futurekiddo.github.io/glaux/), [Ethia](https://futurekiddo.github.io/ethia/), [Nemeus](https://futurekiddo.github.io/nemeus/), [Argeus](https://futurekiddo.github.io/argeus/) y [Graphis](https://futurekiddo.github.io/graphis/).

Las imágenes de la página web (carpeta `docs/`) son de Wikimedia Commons; su autor y su licencia salen al pie de la página.
