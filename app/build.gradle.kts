import java.io.File
import java.time.Duration
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// La clave de firma propia (si está). Sin ella, la versión final se firma con la de depuración.
val clave = Properties().apply {
    val f = rootProject.file("key.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// La versión PUENTE: la última con el paquete de antes (com.nocheconfy.iridia), para mudarse a Argeus sin
// perder nada. Se compila con:  gradlew assembleRelease -Ppuente=true
// Lleva el ContentProvider de la mudanza (mudanza/PuenteMudanza.kt) y, cuando Argeus ya se ha llevado los
// datos, solo enseña «Ya usas Argeus». Sus datos siguen con los nombres de antes (datos/Nombres.kt).
val puente: Boolean = (project.findProperty("puente") as String?) == "true"

android {
    namespace = "com.nocheconfy.argeus"
    compileSdk = 36

    defaultConfig {
        applicationId = if (puente) "com.nocheconfy.iridia" else "com.nocheconfy.argeus"
        minSdk = 29
        targetSdk = 36
        // la 0.4.0 (com.nocheconfy.iridia) era la 5: el puente es la 6, Argeus empezó en la 7 (0.5.0) y la 0.6.0 es la 8
        versionCode = if (puente) 6 else 8
        versionName = if (puente) "0.4.1-puente" else "0.6.0"
        manifestPlaceholders["puente"] = puente.toString()
        buildConfigField("boolean", "PUENTE", puente.toString())
        // el puente se llama «Argeus (antes)»: mientras estén las dos, no hay dos Argeus iguales en el cajón
        resValue("string", "app_name", if (puente) "Argeus (antes)" else "Argeus")
        // el A57 (arm64) y BlueStacks para probar (x86_64): sin las demás el APK pesa la mitad
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        create("propia") {
            if (!clave.isEmpty) {
                storeFile = file(clave.getProperty("storeFile"))
                storeType = clave.getProperty("storeType")
                storePassword = clave.getProperty("storePassword")
                keyAlias = clave.getProperty("keyAlias")
                keyPassword = clave.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (clave.isEmpty) "debug" else "propia")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    testOptions {
        // Las pruebas de la lógica usan org.json de verdad (no el de mentira de Android).
        unitTests.isReturnDefaultValues = true
        // Robolectric necesita los recursos (fuentes, sonidos) para pintar las pantallas de verdad.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.maxHeapSize = "1200m"
            it.jvmArgs("-XX:MaxMetaspaceSize=512m")
            // una JVM por clase de pruebas (Robolectric acumula memoria) y nunca más de 45 min colgada
            it.forkEvery = 1
            it.timeout.set(Duration.ofMinutes(45))
        }
    }
}

val firmarReleaseConRotacion = tasks.register("firmarReleaseConRotacion") {
    val apkRelease = layout.buildDirectory.file("outputs/apk/release/app-release.apk")

    doLast {
        check(!clave.isEmpty) { "Falta key.properties: no se puede firmar el APK release con rotación." }

        val keystore = rootProject.file(checkNotNull(clave.getProperty("storeFile")))
        val lineage = File(checkNotNull(clave.getProperty("lineageFile")))
        val debugKeystore = File(System.getProperty("user.home"), ".android/debug.keystore")
        val buildTools = File(android.sdkDirectory, "build-tools/${android.buildToolsVersion}")
        val apksigner = File(buildTools, "lib/apksigner.jar")
        val java = File(
            File(System.getProperty("java.home"), "bin"),
            if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "java.exe" else "java",
        )
        val apk = apkRelease.get().asFile
        val rotatedApk = File(apk.parentFile, "app-release-rotated.apk")

        check(keystore.isFile) { "No se encuentra el almacén de la clave (la de Iridia, que sigue firmando Argeus): $keystore" }
        check(lineage.isFile) { "No se encuentra la cadena de rotación: $lineage" }
        check(debugKeystore.isFile) { "No se encuentra la clave antigua de Android Debug: $debugKeystore" }
        check(apksigner.isFile) { "No se encuentra apksigner: $apksigner" }
        check(java.isFile) { "No se encuentra Java: $java" }
        check(apk.isFile) { "No se encuentra el APK release: $apk" }
        check(!rotatedApk.exists() || rotatedApk.delete()) { "No se pudo retirar el APK temporal anterior." }

        val storePassword = checkNotNull(clave.getProperty("storePassword"))
        val keyPassword = checkNotNull(clave.getProperty("keyPassword"))
        val keyAlias = checkNotNull(clave.getProperty("keyAlias"))
        val javaCommand = listOf(
            java.absolutePath,
            "-jar",
            apksigner.absolutePath,
            "sign",
            "--ks",
            debugKeystore.absolutePath,
            "--ks-key-alias",
            "androiddebugkey",
            "--ks-pass",
            "pass:android",
            "--key-pass",
            "pass:android",
            "--next-signer",
            "--ks",
            keystore.absolutePath,
            "--ks-key-alias",
            keyAlias,
            "--ks-pass",
            "env:ARGEUS_STORE_PASS",
            "--key-pass",
            "env:ARGEUS_KEY_PASS",
            "--lineage",
            lineage.absolutePath,
            "--rotation-min-sdk-version",
            "29",
            "--v4-signing-enabled",
            "false",
            "--out",
            rotatedApk.absolutePath,
            apk.absolutePath,
        )

        fun runCommand(arguments: List<String>, environment: Map<String, String> = emptyMap()): Int {
            val process = ProcessBuilder(arguments)
                .directory(rootProject.projectDir)
            process.environment().putAll(environment)
            process.inheritIO()
            return process.start().waitFor()
        }

        check(
            runCommand(
                javaCommand,
                mapOf(
                    "ARGEUS_STORE_PASS" to storePassword,
                    "ARGEUS_KEY_PASS" to keyPassword,
                ),
            ) == 0,
        ) { "apksigner no pudo firmar el APK con la rotación." }

        val verifyCommand = listOf(
            java.absolutePath,
            "-jar",
            apksigner.absolutePath,
            "verify",
            "--verbose",
            "--print-certs",
            "--min-sdk-version",
            "29",
            rotatedApk.absolutePath,
        )
        check(runCommand(verifyCommand) == 0) { "La firma rotada no pasó la verificación de apksigner." }
        rotatedApk.copyTo(apk, overwrite = true)
        check(rotatedApk.delete()) { "No se pudo retirar el APK temporal rotado." }
        File(rotatedApk.parentFile, "${rotatedApk.name}.idsig").delete()
    }
}

tasks.configureEach {
    if (name == "packageRelease") {
        finalizedBy(firmarReleaseConRotacion)
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    val compose = "1.11.0-beta02"
    val camara = "1.6.1"
    val workManager = "2.12.0"
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose-android:2.10.0")
    implementation("androidx.compose.ui:ui-android:$compose")
    implementation("androidx.compose.foundation:foundation-android:$compose")
    implementation("androidx.compose.animation:animation-android:$compose")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // La cámara: CameraX (vista previa, foto, análisis a cada fotograma y mandos manuales por Camera2).
    implementation("androidx.camera:camera-core:$camara")
    implementation("androidx.camera:camera-camera2:$camara")
    implementation("androidx.camera:camera-lifecycle:$camara")
    implementation("androidx.camera:camera-view:$camara")
    implementation("androidx.camera:camera-extensions:$camara")
    // Ver a la persona en el móvil, sin internet y gratis (los modelos van dentro de la app):
    // su postura (guía de pose), su cara (encuadre) y su silueta (guía «solo la persona»).
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("com.google.mlkit:pose-detection-accurate:18.0.0-beta5")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("androidx.work:work-runtime-ktx:$workManager")
    implementation("androidx.work:work-multiprocess:$workManager")
    // Y las cosas que no son personas (un perro, un plato, una planta) para «Buscar foto»: el modelo base va dentro.
    implementation("com.google.mlkit:object-detection:17.0.2")
    // Copiar los datos de la foto (objetivo, ISO, fecha…) al revelado.
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20180813")
    // Capturas de cada pantalla y de cada fotograma de las animaciones, sin móvil (Robolectric + Roborazzi).
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.83.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.83.0")
    testImplementation("androidx.compose.ui:ui-test-junit4-android:$compose")
    debugImplementation("androidx.compose.ui:ui-test-manifest:$compose")
}
