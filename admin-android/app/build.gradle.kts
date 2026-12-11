import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

plugins {
    id("com.android.application") version "8.7.3"
    kotlin("android") version "2.0.21"
}

val adminHost = providers.environmentVariable("ASTORE_ADMIN_HOST")
    .orElse("unconfigured.ts.net").get()
val storeHost = providers.environmentVariable("ASTORE_STORE_HOST")
    .orElse("153.115.12.103").get()
val hostPattern = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+")
require(adminHost.length <= 253 && adminHost.matches(hostPattern) && adminHost.endsWith(".ts.net"))
require(storeHost.length <= 253 && storeHost.matches(hostPattern))
val version = providers.environmentVariable("ASTORE_ADMIN_VERSION").orElse("1.0.0").get()
val code = providers.environmentVariable("ASTORE_ADMIN_VERSION_CODE").orElse("1").get()
require(version.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")))
require(code.toIntOrNull()?.let { it in 1..2100000000 } == true)

// 公開中間CAのSPKIだけをpinにし、標準のシステム信頼検証も必須にする。
val caFiles = rootProject.fileTree("trust") { include("*.pem") }
val pins = caFiles.files.map { file ->
    file.inputStream().use { stream ->
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(stream) as X509Certificate
        require(cert.basicConstraints == 0)
        require(cert.subjectX500Principal.name.contains("O=Let's Encrypt"))
        Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded),
        )
    }
}.distinct().sorted()
require(pins.size >= 2)
val generated = layout.buildDirectory.dir("generated/admin-security/res")
val generateAdminSecurity by tasks.registering {
    inputs.files(caFiles)
    inputs.property("adminHost", adminHost)
    outputs.dir(generated)
    doLast {
        val dir = generated.get().asFile.resolve("xml")
        dir.mkdirs()
        val pinXml = pins.joinToString("\n") { "      <pin digest=\"SHA-256\">$it</pin>" }
        dir.resolve("network_security_config.xml").writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
  <base-config cleartextTrafficPermitted="false">
    <trust-anchors><certificates src="system" /></trust-anchors>
  </base-config>
  <domain-config cleartextTrafficPermitted="false">
    <domain includeSubdomains="false">$adminHost</domain>
    <trust-anchors><certificates src="system" /></trust-anchors>
    <pin-set>
$pinXml
    </pin-set>
  </domain-config>
</network-security-config>
""",
        )
    }
}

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
        buildConfigField("String[]", "CA_PINS", pins.joinToString(",", "{", "}") { "\"$it\"" })
    }
    buildFeatures {
        buildConfig = true
    }
    sourceSets.getByName("main").res.srcDir(generated)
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
tasks.named("preBuild").configure {
    dependsOn(generateAdminSecurity)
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
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.80")
}
