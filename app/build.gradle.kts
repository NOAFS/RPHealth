plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    // Provisional: el identificador no se puede cambiar después de publicar en una tienda.
    namespace = "io.github.noafs.rphealth"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.noafs.rphealth"
        minSdk = 28
        targetSdk = 36
        versionCode = 39
        versionName = "0.30.0"
        // En los teléfonos virtuales, el APK de pruebas hace de Urdimbre: otra app, con su nombre y su propio uid.
        // Identificador público del juego en Hardcover. No es una clave.
        buildConfigField("String", "HARDCOVER_CLIENT_ID", "\"40c71947-2b46-4d1d-a1a1-dadac4123393\"")
        testApplicationId = "io.github.noafs.urdimbre"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Clave pública de pruebas, para poder actualizar sin perder la partida. No sirve para publicar.
    signingConfigs.getByName("debug") {
        storeFile = file("pruebas.keystore")
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
    }

    buildTypes {
        // RPHealth Debug: con herramientas de prueba, su nombre y su icono. Lo suyo está en src/debug.
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // La que se instala mientras no esté en las tiendas: igual que la de publicar, firmada con la clave de pruebas.
        // Quien ya la tiene perdería la partida si cambiara su identificador.
        create("previa") {
            initWith(getByName("release"))
            applicationIdSuffix = ".pruebas"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // F-Droid rechaza el bloque cifrado de dependencias que solo puede leer Google.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        managedDevices.localDevices {
            // La más antigua que admite el juego. No existe en la variante ligera de las demás.
            create("api28") { device = "Pixel 2"; apiLevel = 28; systemImageSource = "aosp"; require64Bit = true }
            create("api30") { device = "Pixel 2"; apiLevel = 30; systemImageSource = "aosp-atd" }
            create("api34") { device = "Pixel 2"; apiLevel = 34; systemImageSource = "aosp-atd" }
            create("api36") { device = "Pixel 2"; apiLevel = 36; systemImageSource = "aosp-atd" }
        }
    }

    sourceSets {
        getByName("test").java.directories += "src/sharedTest/java"
        getByName("androidTest").java.directories += "src/sharedTest/java"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.health.connect)
    implementation(libs.okhttp)
    // Su biblioteca para HKDF se cambia por la de Bouncy Castle. Está en HKDF.kt.
    implementation(libs.kage) { exclude("at.favre.lib", "hkdf") }
    implementation(libs.bouncycastle)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.test.junit4)
    debugImplementation(libs.compose.test.manifest)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
}
