# Argeus

**La cámara que te ayuda a encuadrar.** Mira lo que tienes delante, te marca dónde hay una buena foto y te guía hasta ella, con colores de película y cámaras de antes.

Antes se llamaba Iridia. Su nombre viene de Argos, el gigante de cien ojos que lo veía todo.

Página: https://futurekiddo.github.io/argeus/

![Argeus](docs/media/01-buscar-foto.webp)

## Qué hace

- **Buscar foto:** marca los mejores encuadres de lo que ves, cada uno con su nota, y te dice hacia dónde mover el móvil.
- **Películas y cámaras:** carretes y diecisiete cámaras de antes, cada una con su color, su grano, su flash y su marco.
- **Guía de pose:** una foto de tu galería como guía; dispara sola cuando tu pose coincide.
- **Pro:** la luz, el blanco y el enfoque a mano.
- **Al PC:** manda tus fotos a tu ordenador con Elysium, por la Wi-Fi de casa.
- Todo pasa en el móvil y sin internet.

## Descargar

- **APK:** en [la última versión](https://github.com/FutureKiddo/argeus/releases/latest).
- **Tienda de Elysium:** en Elysium para Android o en Ágora, en el PC, busca Argeus y pulsa Instalar.

## Desarrollo

App de Android en Kotlin con Jetpack Compose, CameraX y ML Kit.

```bash
./gradlew testDebugUnitTest   # los tests
./gradlew assembleDebug       # una APK de pruebas
./gradlew assembleRelease     # APK release con rotación de firma
```

La APK release necesita `key.properties` (ignorado por Git) con la clave propia y `lineageFile`, que apunta a la cadena V3 desde el certificado anterior. Mantén el almacén y la cadena fuera del repositorio; el release falla si no puede firmar y verificar la rotación.

## Licencia

Código abierto bajo la [GPL-3.0](LICENSE). Es parte de la familia Elysium: [Elysium](https://futurekiddo.github.io/elysium/), [Elysium para Android](https://futurekiddo.github.io/elysium-movil/), [Apolus](https://futurekiddo.github.io/apolus/), [Glaux](https://futurekiddo.github.io/glaux/), [Ethia](https://futurekiddo.github.io/ethia/), [Nemeus](https://futurekiddo.github.io/nemeus/) e [Argeus](https://futurekiddo.github.io/argeus/).

Las imágenes de la página web (carpeta `docs/`) son de Wikimedia Commons; su autor y su licencia salen al pie de la página.
