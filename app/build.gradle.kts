import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Firebase: google-services.json is created by the Firebase console
// setup and dropped into app/. The plugin is applied ONLY when the
// file exists, so the project builds before Firebase is ready and
// push simply stays inactive (FCM calls are guarded at runtime).
if (project.file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.smmten.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.smmten.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 100
        versionName = "1.0.0"
        resourceConfigurations.add("en")
    }

    // Stable signing, same pattern as ePlayHD: CI debug builds use a
    // fresh random keystore each run unless a dedicated keystore is
    // in the repo, which would make in-app updates refuse to install
    // over the old app. Inert until app/smmten-signing.keystore
    // exists. Passwords are public by design; the trust anchor is
    // the App Manager-controlled apk_url.
    if (project.file("smmten-signing.keystore").exists()) {
        signingConfigs {
            create("stable") {
                storeFile = project.file("smmten-signing.keystore")
                storePassword = "smmten-app-signing"
                keyAlias = "smmten"
                keyPassword = "smmten-app-signing"
            }
        }
    }

    buildTypes {
        debug {
            if (project.file("smmten-signing.keystore").exists()) {
                signingConfig = signingConfigs.getByName("stable")
            }
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            if (project.file("smmten-signing.keystore").exists()) {
                signingConfig = signingConfigs.getByName("stable")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // Launcher PNGs are stored as .b64 text in app/icon-b64 (binary
    // files cannot go through the GitHub contents API) and decoded
    // into a generated res dir at build time. They must NOT live in
    // src/main/res: the resource merger rejects .b64 files there.
    sourceSets {
        getByName("main") {
            res.srcDir(layout.buildDirectory.dir("generated/iconRes"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

val decodeIcons = tasks.register("decodeIcons") {
    val srcDir = layout.projectDirectory.dir("icon-b64")
    val outDir = layout.buildDirectory.dir("generated/iconRes")
    inputs.dir(srcDir)
    outputs.dir(outDir)
    doLast {
        val out = outDir.get().asFile
        srcDir.asFile.listFiles { f -> f.name.endsWith(".png.b64") }
            ?.forEach { f ->
                // mipmap-mdpi-ic_launcher.png.b64 -> mipmap-mdpi/ic_launcher.png
                val base = f.name.removeSuffix(".b64")
                val density = base.substringBefore("-ic_")
                val fileName = "ic_" + base.substringAfter("-ic_")
                val dest = File(out, "$density/$fileName")
                dest.parentFile.mkdirs()
                dest.writeBytes(
                    Base64.getMimeDecoder()
                        .decode(f.readText())
                )
            }
    }
}
tasks.named("preBuild") { dependsOn(decodeIcons) }

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation(platform("com.google.firebase:firebase-bom:32.8.1"))
    implementation("com.google.firebase:firebase-messaging-ktx")
}
