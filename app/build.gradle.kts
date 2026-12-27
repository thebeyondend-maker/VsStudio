plugins {
    id("com.android.application")
    id("com.chaquo.python")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mobileide"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.mobileide"
        minSdk = 26
        targetSdk = 28 // required to run the local compiler
        versionCode = 7
        versionName = "0.8"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    signingConfigs {
        create("app") {
            storeFile = file("release.p12")
            storeType = "pkcs12"
            storePassword = "mobileide"
            keyAlias = "mobileide"
            keyPassword = "mobileide"
        }
    }
    buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("app") } }
    androidResources { noCompress += "tgz" }
    buildFeatures { compose = true }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("org.luaj:luaj-jse:3.0.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
}

chaquopy {
    defaultConfig {
        version = "3.11"
        pyc { src = false }
    }
}

val toolchain by tasks.registering(Exec::class) {
    workingDir = rootDir
    commandLine("python3", "toolchain.py")
    isIgnoreExitValue = true
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(toolchain) }
