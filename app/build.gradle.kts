import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// CI supplies a private keystore (never committed) so that each build installs over the last.
// Without it the build is signed with this machine's throwaway debug key.
val keystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")

val sherpaVersion = "1.12.14"
val sherpaSha256 = "5a629a899888cb2760e245d9d5340858b15591aee7fa13644cf57199ff2829b9"

android {
    namespace = "com.chintu.assistant"
    buildFeatures { aidl = true }
    compileSdk = 35

    defaultConfig {
        applicationId = "com.chintu.assistant"
        minSdk = 29
        targetSdk = 35
        versionCode = System.getenv("BUILD_NUMBER")?.toInt() ?: 1
        versionName = "1.5.$versionCode"
        // Phones only: leaving out the emulator libraries halves the download.
        ndk { abiFilters += "arm64-v8a" }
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
        // The published APK: not debuggable (so a computer can't read the app's data) and shrunk.
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystorePath != null) "stable" else "debug")
        }
    }

    packaging {
        // The app talks to the detector through Java only.
        jniLibs.excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so", "**/libonnxruntime4j_jni.so")
        resources.excludes += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    // "Hey Chintu" detector (Apache 2.0), published only as a GitHub release file.
    implementation("com.k2fsa:sherpa-onnx:$sherpaVersion@aar")
    // Shizuku (MIT): lets the call helper run with the access needed to speak on a call.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.icegreen:greenmail:1.6.15") {
        exclude(group = "com.sun.mail")
        exclude(group = "jakarta.mail")
    }
    testImplementation("org.json:json:20240303")
}

// The file comes from outside Maven, so check it is the one this was built and tested with.
val verifySherpa by tasks.registering {
    val aar = configurations.detachedConfiguration(dependencies.create("com.k2fsa:sherpa-onnx:$sherpaVersion@aar"))
    doLast {
        val digest = MessageDigest.getInstance("SHA-256").digest(aar.singleFile.readBytes())
        check(digest.joinToString("") { "%02x".format(it) } == sherpaSha256) { "sherpa-onnx download does not match" }
    }
}
tasks.named("preBuild") { dependsOn(verifySherpa) }
