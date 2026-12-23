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

    // Signing config is populated only if the CI env vars are present.
    // Local builds and CI builds without the secrets fall through to debug signing.
    signingConfigs {
        create("release") {
            // Treat empty env vars (what GH Actions substitutes for unset secrets) as absent,
            // not as a literal empty-string password. PKCS#12 requires the same password for
            // store and key, so SIGNING_KEY_PASSWORD defaults to SIGNING_KEYSTORE_PASSWORD.
            fun env(name: String): String? =
                System.getenv(name)?.takeIf { it.isNotEmpty() }

            val keystorePath = env("SIGNING_KEYSTORE_PATH")
            if (keystorePath != null && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storeType = "PKCS12"
                storePassword = env("SIGNING_KEYSTORE_PASSWORD")
                keyAlias = env("SIGNING_KEY_ALIAS")
                keyPassword = env("SIGNING_KEY_PASSWORD") ?: env("SIGNING_KEYSTORE_PASSWORD")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Prefer the release signing config if its keystore materialized; otherwise fall back
            // so local builds and CI runs without the signing secrets still produce an APK.
            signingConfig = signingConfigs.getByName("release")
                .takeIf { it.storeFile != null }
                ?: signingConfigs.getByName("debug")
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
