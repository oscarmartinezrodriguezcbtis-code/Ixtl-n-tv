plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "mx.ixtlan.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "mx.ixtlan.tv"
        minSdk = 21
        targetSdk = 35
        // GitHub Actions pone GITHUB_RUN_NUMBER: cada build sube la versión (lo usa la auto-actualización)
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.1.$build"

        // Proyecto Supabase del portal (misma URL y llave pública anon que usa el portal web)
        buildConfigField("String", "SUPABASE_URL", "\"https://jgajvinjzgjhnwedhybv.supabase.co/\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImpnYWp2aW5qemdqaG53ZWRoeWJ2Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY0NDU1MzgsImV4cCI6MjExMjAyMTUzOH0.p8X5ZV8Cv5S3apPfFEv0_klztJag97eSZKqO8_qpLec\"")
        buildConfigField("String", "PORTAL_URL", "\"inspiring-gumption-75c57b.netlify.app\"")
        buildConfigField("String", "GITHUB_REPO", "\"oscarmartinezrodriguezcbtis-code/Ixtl-n-tv\"")
    }

    // Firma FIJA: todas las versiones deben firmarse con la misma llave para poder actualizarse encima.
    signingConfigs {
        create("ixtlan") {
            storeFile = file("ixtlan-tv.keystore")
            storePassword = "ixtlantv"
            keyAlias = "ixtlantv"
            keyPassword = "ixtlantv"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("ixtlan")
        }
        release {
            signingConfig = signingConfigs.getByName("ixtlan")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    // AndroidX base
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Red
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Persistencia del token
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Reproductor
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Logos de canales
    implementation("io.coil-kt:coil-compose:2.7.0")
}
