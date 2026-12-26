plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

// The only place to change for a new version. The updater compares codes made the same way from
// release tags, so 1.2.3 is always 1002003.
val appVersion = "1.1.2"

android {
    namespace = "com.android.airlink"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.android.airlink"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersion.split(".").map(String::toInt).let { (major, minor, patch) ->
            major * 1_000_000 + minor * 1_000 + patch
        }
        versionName = appVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        // Updates only install over an app signed with the same key. The release workflow provides it.
        create("release") {
            providers.environmentVariable("AIRLINK_KEYSTORE").orNull?.let {
                storeFile = file(it)
                storePassword = System.getenv("AIRLINK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("AIRLINK_KEY_ALIAS")
                keyPassword = System.getenv("AIRLINK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlinOptions {
        jvmTarget = "21"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":designsystem"))
    implementation(project(":core:permissions"))
    implementation(project(":core:logging"))
    implementation(project(":core:notification"))
    
    implementation(project(":feature:discovery"))
    implementation(project(":feature:transfer"))
    implementation(project(":feature:receive"))
    implementation(project(":feature:history"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:qr"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:pairing"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.timber)
}
