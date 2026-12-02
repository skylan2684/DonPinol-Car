plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.donpinol.car"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.donpinol.car"
        minSdk = 21
        targetSdk = 34
        versionCode = (System.getenv("DP_VERSION") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("DP_VERSION") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        // Servidor de Roxy (no es secreto; la llave de OpenAI vive solo en el servidor).
        // Direccion publica por defecto; sin clave en la APK: cada radio se empareja con un codigo de un solo uso.
        buildConfigField("String", "ROXY_URL", "\"" + (System.getenv("ROXY_URL")?.takeIf { it.isNotBlank() } ?: "https://roxy-donpinol-car.vercel.app/api/roxy") + "\"")
    }

    buildFeatures {
        buildConfig = true
    }

    flavorDimensions += "destino"
    productFlavors {
        create("radio") {
            dimension = "destino"
            buildConfigField("boolean", "MUSIC_ACCESS", "true")
        }
        create("telefono") {
            dimension = "destino"
            buildConfigField("boolean", "MUSIC_ACCESS", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Con UNSIGNED=1 (flujo de firma DonPinol) la APK sale sin firmar.
            if (System.getenv("UNSIGNED") == null) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Mapa real (OpenStreetMap): gratis, abierto, sin llaves ni cuenta.
    implementation("org.osmdroid:osmdroid-android:6.1.18")
    // WebSocket para la prueba directa con OpenAI en tiempo real.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Solo para las pruebas automáticas; no va dentro de la APK.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
