# A Store Android アプリ

WP9。設計書11・05a・09・12に従う。接続先は https://penaceoc.com。
Android SDK 35、JDK 17、Gradle 8.9。ローカルでは `./gradlew test`、`./gradlew ktlintCheck`、
`./gradlew assembleDebug`。署名用の値はコミットしない。

## 試験

必須ID WP9-U01〜U30、統合試験 WP9-X01（指示書の列挙が31件のため）を記述。
未実行。Android 実機、JVM、ktlint、APKビルドは別途検証が必要。

Gradle 8.9 の公式 Wrapper を使用（配布ZIPのSHA-256を固定）。
