# Iridia

**La cámara que te ayuda a encuadrar.** Mira lo que tienes delante, te marca dónde hay una buena foto y te guía hasta ella, con colores de película y cámaras de antes.

Página: https://futurekiddo.github.io/iridia/

![Iridia](docs/media/01-buscar-foto.webp)

## Qué hace

- **Buscar foto:** marca los mejores encuadres de lo que ves, cada uno con su nota, y te dice hacia dónde mover el móvil.
- **Películas y cámaras:** carretes y diecisiete cámaras de antes, cada una con su color, su grano, su flash y su marco.
- **Guía de pose:** una foto de tu galería como guía; dispara sola cuando tu pose coincide.
- **Pro:** la luz, el blanco y el enfoque a mano.
- Todo pasa en el móvil y sin internet.

## Descargar

- **APK:** en [la última versión](https://github.com/FutureKiddo/iridia/releases/latest).
- **Tienda de Elysium:** en Elysium para Android o en Ágora, en el PC, busca Iridia y pulsa Instalar.

## Desarrollo

App de Android en Kotlin con Jetpack Compose, CameraX y ML Kit.

```bash
./gradlew testDebugUnitTest   # los tests
./gradlew assembleDebug       # una APK de pruebas
```

La APK firmada necesita una clave propia en `key.properties`, que no está en el repositorio.

## Licencia

Código abierto bajo la [GPL-3.0](LICENSE). Es parte de la familia Elysium: [Elysium](https://futurekiddo.github.io/elysium/), [Elysium para Android](https://futurekiddo.github.io/elysium-movil/), [Apolus](https://futurekiddo.github.io/apolus/), [Glaux](https://futurekiddo.github.io/glaux/), [Kosmia](https://futurekiddo.github.io/kosmia/), [Nemeus](https://futurekiddo.github.io/nemeus/) e [Iridia](https://futurekiddo.github.io/iridia/).

Las imágenes griegas de la página web (carpeta `docs/`) son de Wikimedia Commons y del Metropolitan Museum of Art; su autor y su licencia salen al pie de la página.
