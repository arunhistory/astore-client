// 15 §8.2：Godot 4.2 以上の Android プラグイン v2。中身は sdk/kotlin の PenACE のサービスをそのまま使う。
plugins {
    id("com.android.library") version "8.7.3"
    kotlin("android") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
}
android {
    namespace = "com.arunhistory.penace.godot"
    compileSdk = 35
    defaultConfig {
        minSdk = 24
    }
    buildFeatures {
        aidl = true
    }
    sourceSets["main"].apply {
        java.srcDir("../../kotlin/src/main/kotlin/com/arunhistory/penace")
        aidl.srcDir("../../kotlin/src/main/aidl")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
dependencies {
    compileOnly("org.godotengine:godot:4.3.0.stable")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}

// 組み立てた AAR を Godot のアドオンの置き場へ写す（bin は git に入れない）。
tasks.register<Copy>("copyToAddon") {
    dependsOn("assembleRelease")
    from(layout.buildDirectory.file("outputs/aar/penace-services-release.aar"))
    into("../addons/penace_services/bin")
}
