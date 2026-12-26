import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.arunhistory.penace"
version = "1.0.0"

kotlin { jvmToolchain(21) }

dependencies {
    implementation("com.arunhistory.penace:shared")
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("net.java.dev.jna:jna-platform:5.15.0")
    testImplementation("junit:junit:4.13.2")
}

// 開発用の平文の鍵置き場（-Dpenace.dev=true）は試験と Linux の確認だけ。本番の組み立てでは使えない（20 §3.9）。
tasks.withType<JavaExec>().configureEach { systemProperty("penace.dev", "true") }
tasks.test { systemProperty("penace.dev", "true") }

compose.desktop {
    application {
        mainClass = "com.arunhistory.penace.launcher.MainKt"
        // 手元の確認用（PENACE_JVM_ARGS）。配る組み立てには入らない。
        System.getenv("PENACE_JVM_ARGS")?.split(" ")?.filter { it.isNotBlank() }?.let { jvmArgs += it }
        nativeDistributions {
            targetFormats(TargetFormat.AppImage)
            packageName = "PenACE.oc"
            packageVersion = "1.0.0"
            vendor = "arun.co"
            modules("java.net.http", "jdk.httpserver", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                menuGroup = "PenACE.oc"
                upgradeUuid = "9c1d2f0e-6a4b-4e8e-9a1f-5b7d3c2e1a40"
                iconFile.set(project.file("packaging/icon.ico"))
            }
        }
    }
}
