// 20 §3.1：Windows ランチャー（Compose Desktop）。共有モジュール shared を取り込む。
pluginManagement { repositories { gradlePluginPortal(); mavenCentral(); google() } }
dependencyResolutionManagement { repositories { mavenCentral(); google() } }
rootProject.name = "launcher"
includeBuild("../shared")
