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

android {
    namespace = "com.nocheconfy.iridia"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nocheconfy.iridia"
        minSdk = 29
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"
        // el A57 (arm64) y BlueStacks para probar (x86_64): sin las demás el APK pesa la mitad
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        create("propia") {
            if (!clave.isEmpty) {
                storeFile = file(clave.getProperty("storeFile"))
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

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    val compose = "1.11.0-beta02"
    val camara = "1.6.1"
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
