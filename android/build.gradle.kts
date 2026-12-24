plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.0.21"
    kotlin("plugin.compose") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
    id("org.jlleitschuh.gradle.ktlint") version "12.1.2"
}
android {
    namespace = "com.arunhistory.store"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arunhistory.store"
        minSdk = 26
        targetSdk = 35
        versionName = providers.gradleProperty("versionName").orElse("1.2.0").get()
        versionCode = providers.gradleProperty("versionCode").orElse("10200").get().toInt()
    }
    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    signingConfigs {
        if (System.getenv("ASTORE_KEYSTORE") != null) {
            create("operator") {
                storeFile = file(System.getenv("ASTORE_KEYSTORE"))
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("operator")
        }
    }
}
dependencies {
    implementation("com.arunhistory.penace:shared:1.0.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("astore.android.source", projectDir.resolve("src/main").canonicalPath)
}

val verifyProductionSignoffKeys by tasks.registering {
    inputs.file("src/main/assets/penace/signoff-keys.json")
    doLast {
        val value = groovy.json.JsonSlurper().parse(file("src/main/assets/penace/signoff-keys.json")) as Map<*, *>
        check(value["test_only"] == false) { "本番の運営者公開鍵が必要です" }
        val keys = value["keys"] as? List<*> ?: error("keys がありません")
        // 1.2.0 だけは「鍵の登録待ち」（pending: true・鍵 0 本）を許す。鍵を入れたら pending を外す。
        if (value["pending"] == true) {
            check(keys.isEmpty()) { "鍵の登録待ちに鍵は入れません" }
        } else {
            check(keys.isNotEmpty()) { "本番の運営者公開鍵が必要です" }
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyProductionSignoffKeys)
}
