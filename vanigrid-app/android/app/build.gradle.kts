plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val customApiBaseUrl: String? = project.findProperty("vanigridApiBaseUrl") as String?

android {
    namespace = "com.vanigrid"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vanigrid.wear"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // Android Emulator host loopback to local Dockerized backend on port 8000
            val debugUrl = customApiBaseUrl ?: "http://10.0.2.2:8000"
            buildConfigField("String", "API_BASE_URL", "\"$debugUrl\"")
            buildConfigField("Boolean", "ALLOW_DEV_FIXTURES", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Production strictly requires HTTPS
            val releaseUrl = customApiBaseUrl ?: "https://api.vanigrid.app"
            buildConfigField("String", "API_BASE_URL", "\"$releaseUrl\"")
            buildConfigField("Boolean", "ALLOW_DEV_FIXTURES", "false")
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val wearComposeVersion = "1.5.0"
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")

    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Native Wear OS Jetpack Compose + Material 3 Expressive (1.5.0)
    implementation("androidx.wear.compose:compose-foundation:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-material3:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-navigation:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-ui-tooling:$wearComposeVersion")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material:material-icons-extended")

    // Local preferences persistence
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Coroutines, OkHttp networking, and Kotlinx Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
