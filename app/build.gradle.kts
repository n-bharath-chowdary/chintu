plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// CI supplies a private keystore (never committed) so that each build installs over the last.
// Without it the build is signed with this machine's throwaway debug key.
val keystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")

android {
    namespace = "com.chintu.assistant"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.chintu.assistant"
        minSdk = 29
        targetSdk = 35
        versionCode = System.getenv("BUILD_NUMBER")?.toInt() ?: 1
        versionName = "1.0.$versionCode"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("stable") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                // Not a secret: the keystore file itself is what is kept private. The "jarvis" alias is
                // the app's first name; changing it would break the keystore already in use.
                storePassword = "jarvis-debug"
                keyAlias = "jarvis"
                keyPassword = "jarvis-debug"
            }
        }
    }

    buildTypes {
        debug {
            if (keystorePath != null) signingConfig = signingConfigs.getByName("stable")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
