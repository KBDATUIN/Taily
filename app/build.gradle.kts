import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

val localProperties = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}
val cartoApiKey = localProperties.getProperty("carto.api.key", "").trim()
val mqttHost = localProperties.getProperty("mqtt.host", "").trim()
val mqttPort = localProperties.getProperty("mqtt.port", "8883").trim().toIntOrNull() ?: 8883
val mqttUser = localProperties.getProperty("mqtt.user", "").trim()
val mqttPass = localProperties.getProperty("mqtt.pass", "").trim()

fun buildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.example.pawtrack"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.pawtrack"
        // The project brief asks for minSdk 24 and targetSdk 34.
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // CARTO Basemaps key, supplied locally via local.properties (never committed).
        buildConfigField("String", "CARTO_API_KEY", "\"$cartoApiKey\"")

        // HiveMQ Cloud broker used by the MQTT tracker firmware (pet/<deviceId>/data).
        // Left empty in local.properties = MQTT tracker ingest disabled.
        buildConfigField("String", "MQTT_HOST", buildConfigString(mqttHost))
        buildConfigField("int", "MQTT_PORT", mqttPort.toString())
        buildConfigField("String", "MQTT_USER", buildConfigString(mqttUser))
        buildConfigField("String", "MQTT_PASS", buildConfigString(mqttPass))
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    // AndroidX / Material UI
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity.ktx)
    implementation(libs.constraintlayout)
    implementation(libs.recyclerview)
    implementation(libs.fragment)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.work.runtime)

    // Firebase (BoM keeps all Firebase versions in sync)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.database)
    implementation(libs.firebase.messaging)

    // Google OAuth 2.0 / OpenID Connect sign-in via Credential Manager
    implementation(libs.credentials)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.googleid)

    // Fused (GPS + network) location
    implementation(libs.play.services.location)
    implementation(libs.exifinterface)

    // OpenStreetMap map (no Google Maps API key or billing needed)
    implementation(libs.osmdroid)

    // MQTT tracker ingest (HiveMQ Cloud topics pet/<deviceId>/data and pet/<deviceId>/cmd)
    implementation(libs.paho.mqtt)

    // Image loading and QR scanning
    implementation(libs.glide)
    implementation(libs.zxing.embedded)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
