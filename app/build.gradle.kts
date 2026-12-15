plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "co.orientasalud.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "co.orientasalud.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "0.9-prototipo"
        ndk {
            // Solo celulares reales (reduce el tamaño del APK)
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Firma fija para el prototipo: así cada APK nuevo se instala encima del anterior.
    // Solo para pruebas; la versión de la Play Store usará una firma privada.
    signingConfigs {
        getByName("debug") {
            storeFile = file("prototipo.keystore")
            storePassword = "orienta123"
            keyAlias = "prototipo"
            keyPassword = "orienta123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Pestaña de Chrome dentro de la app para la página de pago de Wompi
    implementation("androidx.browser:browser:1.8.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Firebase: cuentas (Authentication) y base de datos en tiempo real (Firestore)
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Agora: videollamadas
    implementation("io.agora.rtc:full-rtc-basic:4.6.4")
}
