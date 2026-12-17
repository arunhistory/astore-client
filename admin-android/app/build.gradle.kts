plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.0.21"
}

val adminHost = providers.environmentVariable("ASTORE_ADMIN_HOST")
    .orElse("unconfigured.ts.net").get()
val storeHost = providers.environmentVariable("ASTORE_STORE_HOST")
    .orElse("penaceoc.com").get()
val hostPattern = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+")
require(adminHost.length <= 253 && adminHost.matches(hostPattern) && adminHost.endsWith(".ts.net"))
require(storeHost.length <= 253 && storeHost.matches(hostPattern))
val version = providers.environmentVariable("ASTORE_ADMIN_VERSION").orElse("1.0.0").get()
val code = providers.environmentVariable("ASTORE_ADMIN_VERSION_CODE").orElse("1").get()
require(version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
require(code.toIntOrNull()?.let { it in 1..2100000000 } == true)

val keyStoreFile = providers.environmentVariable("ASTORE_ADMIN_KEYSTORE").orNull
val signingValues = listOf(
    "ASTORE_ADMIN_KEYSTORE_PASSWORD",
    "ASTORE_ADMIN_KEY_ALIAS",
    "ASTORE_ADMIN_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull }

android {
    namespace = "com.arunhistory.store.admin"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arunhistory.store.admin"
        // Android 11の端末認証付きKeystore APIを使用する。
        minSdk = 30
        targetSdk = 35
        versionCode = code.toInt()
        versionName = version
        buildConfigField("String", "ADMIN_HOST", "\"$adminHost\"")
        buildConfigField("String", "STORE_HOST", "\"$storeHost\"")
    }
    buildFeatures {
        buildConfig = true
    }
    signingConfigs {
        if (keyStoreFile != null && signingValues.values.all { !it.isNullOrBlank() }) {
            create("operator") {
                storeFile = file(keyStoreFile)
                storePassword = signingValues.getValue("ASTORE_ADMIN_KEYSTORE_PASSWORD")
                keyAlias = signingValues.getValue("ASTORE_ADMIN_KEY_ALIAS")
                keyPassword = signingValues.getValue("ASTORE_ADMIN_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("operator")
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
tasks.matching { it.name == "assembleRelease" || it.name == "packageRelease" }.configureEach {
    doFirst {
        require(adminHost != "unconfigured.ts.net") { "ADMIN_HOSTが未設定です" }
        require(keyStoreFile != null && signingValues.values.all { !it.isNullOrBlank() }) {
            "管理アプリ専用の署名設定が必要です"
        }
    }
}

dependencies {
    implementation("androidx.browser:browser:1.8.0")
    testImplementation("junit:junit:4.13.2")
    // A17 はWebViewで同じJSを実行する。JVM試験のみでその契約を直接検証する。
    testImplementation("org.mozilla:rhino:1.7.15")
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.80")
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty(
        "astore.demographics.contract",
        rootProject.projectDir.resolve("../admin/src/lib/demographics-contract.js").canonicalPath,
    )
}
