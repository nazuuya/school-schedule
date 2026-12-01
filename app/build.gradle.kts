plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.schedule"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.nazuuya.uroki"
        minSdk = 26
        targetSdk = 35
        // CI passes the workflow run number, so every release has a higher versionCode.
        versionCode = System.getenv("RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.0.${System.getenv("RUN_NUMBER") ?: "0"}"
    }

    signingConfigs {
        create("release") {
            // Values come from GitHub Actions secrets; see .github/workflows/build.yml
            storeFile = file("keystore.jks")
            storePassword = System.getenv("STORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("STORE_PASSWORD") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    packaging {
        // Tesseract and another dependency both ship libjpeg.so; either copy works.
        jniLibs.pickFirsts += setOf("lib/*/libjpeg.so")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    implementation("com.github.adaptech-cz:Tesseract4Android:4.8.0") {
        // The OpenMP build duplicates the same native libraries; the plain one is enough.
        exclude(module = "tesseract4android-openmp")
    }
}
