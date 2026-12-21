plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.cobods.gl"
    compileSdk = 35
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        // Keep this distinct from the original GL APK so both apps can coexist.
        applicationId = "com.cobods.glweb"
        minSdk = 23
        targetSdk = 35
        versionCode = 10410
        versionName = "4.9.1"
    }

    val stableStorePath = System.getenv("GL_KEYSTORE_PATH")
    val stableStorePassword = System.getenv("GL_KEYSTORE_PASSWORD")
    val stableKeyAlias = System.getenv("GL_KEY_ALIAS")
    val stableKeyPassword = System.getenv("GL_KEY_PASSWORD")

    if (!stableStorePath.isNullOrBlank() &&
        !stableStorePassword.isNullOrBlank() &&
        !stableKeyAlias.isNullOrBlank() &&
        !stableKeyPassword.isNullOrBlank()
    ) {
        signingConfigs {
            create("stable") {
                storeFile = file(stableStorePath)
                storePassword = stableStorePassword
                keyAlias = stableKeyAlias
                keyPassword = stableKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // When repository signing secrets are configured, debug APKs use the
            // same stable certificate so later builds can update-install in place.
            if (!stableStorePath.isNullOrBlank() &&
                !stableStorePassword.isNullOrBlank() &&
                !stableKeyAlias.isNullOrBlank() &&
                !stableKeyPassword.isNullOrBlank()
            ) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
        release {
            isMinifyEnabled = false
            if (!stableStorePath.isNullOrBlank() &&
                !stableStorePassword.isNullOrBlank() &&
                !stableKeyAlias.isNullOrBlank() &&
                !stableKeyPassword.isNullOrBlank()
            ) {
                signingConfig = signingConfigs.getByName("stable")
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}
