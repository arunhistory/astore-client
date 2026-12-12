# Kotlin A Store SDK

Android ライブラリ。JDK 17・Android SDK 35・Gradle 8.9 を使用する構成。
実行時依存は OkHttp と kotlinx.serialization。Androidアプリからライブラリを参照して組み込みます。

```kotlin
val update = AStore.checkUpdate(applicationContext, "kingdom30", versionCode)
AStore.showUpdateDialog(activity, update)
```

起動時のコルーチンから呼びます。通信は非同期、10秒でタイムアウト、確認はslugごとに24時間に1回。
error / skipped はゲームを停止しない。required はダイアログをキャンセルできない。
既定の接続先は `https://penaceoc.com/` です。ドメイン変更時は起動前に AStore.configure("https://新しいホスト/") を呼びます。
Androidのストアアプリを開けない場合は取得案内に移動します。

試験：sdk/kotlin で `gradle testDebugUnitTest`（JUnit＋MockWebServer 6件）。
Gradle wrapperのバイナリは同梱していないため、指定版のGradleを使います。
