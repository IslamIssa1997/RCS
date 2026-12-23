plugins {
    id("com.android.application")
}

android {
    namespace = "com.islam.rcsunblock"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.islam.rcsunblock"
        minSdk = 27
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Debug-signed is fine for LSPosed modules - LSPosed doesn't care about signature.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
}
