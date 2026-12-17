plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "bi.tapay.platform.cartography"
    compileSdk = 35

    defaultConfig {
        applicationId = "bi.tapay.platform.cartography"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "SYNC_BASE_URL", "\"\"")
        buildConfigField("String", "CREATE_ROUTE_PATH", "\"/api/v1/route/create-route\"")
        buildConfigField("String", "UPDATE_ROUTE_PATH", "\"/api/v1/route/update-route\"")
        buildConfigField("String", "ALL_ROUTES_PATH", "\"/api/v1/route/all-routes\"")
        buildConfigField("String", "CREATE_STOP_PATH", "\"/api/v1/bus-stop/create-busStop\"")
        buildConfigField("String", "UPDATE_STOP_PATH", "\"/api/v1/bus-stop/update-busStop\"")
        buildConfigField("String", "ALL_STOPS_PATH", "\"/api/v1/bus-stop-lookup/all-busStop\"")
    }

    buildTypes {
        debug {
            buildConfigField("String", "SYNC_BASE_URL", "\"http://192.168.4.40:8950\"")
            buildConfigField("Boolean", "STRICT_DEVICE_SECURITY", "false")
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("String", "SYNC_BASE_URL", "\"\"")
            buildConfigField("Boolean", "STRICT_DEVICE_SECURITY", "true")
            ndk {
                debugSymbolLevel = "NONE"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("net.zetetic:sqlcipher-android:4.5.6@aar")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}