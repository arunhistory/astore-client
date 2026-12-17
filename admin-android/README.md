# A Store 専用管理アプリ

設計書12 §5B・§5B.2a・§5C・WP11。ストアアプリとは別の
`com.arunhistory.store.admin`。Android 11以上（認証付きKeystore API）。
JDK 17、Gradle 8.9、Android SDK 35で組み立てる。

## 管理接続

- 運営者のTailscale端末に限定する。管理ホストはビルド時に
  `ASTORE_ADMIN_HOST`、公開ホストは `ASTORE_STORE_HOST` で指定（既定 `penaceoc.com`）。
  公開側の接続先は `https://penaceoc.com`。管理側は従来どおり Tailscale の 8443。
  管理ホスト未設定のビルドは接続できない。
- TailscaleのVPN経路、tailnetのアドレス範囲、指定ホストの標準TLS検証・証明書名の一致、
  証明書なしの403を確認してから管理機能を開く。
  VPN名だけでは接続済みと判断しない。実際のタグ・ACLはサーバー側で管理する。
- 初回は8桁コード・端末名を入力。KeystoreにP-256鍵を生成し、本人確認後に
  CSRを送る。秘密鍵は保存領域外へ出さない。
- 登録証明書のみアプリ専用no-backup領域に原子的に保存する。
  更新では同じ鍵を使い、失敗時に旧証明書を破棄しない。\n  期限内の旧証明書がサーバーで有効な場合は、その証明書で接続を続けられる。
  登録応答を失った場合は運営者が登録・失効状態を確認する。
- 管理WebViewは指定のHTTPS:8443/admin配下に限定する。
  新規のWebView表示前にmTLSでセッションAPIの端末確認を通す。\n  管理ログイン・TOTPは既存のWeb画面を使用する。
  A14の2種類の許可URLだけCustom Tabに渡し、戻ると一覧を読み直す。
- 証明書エラーはすべて拒否。JS bridge・外部WebView・平文通信・
  ファイルURL・第三者Cookieは許可しない。\n  サブリソースのリダイレクトはWebView APIの制約があるため、\n  サーバーの同一オリジンCSPと合わせて制限する。
- FLAG_SECUREを設定し、バックグラウンド5分後に再本人確認する。
  期限30日前から前面復帰時に証明書を更新する。

## 試験

```sh
cd admin-android
gradle :app:testDebugUnitTest
```

JVM必須12件（WP11-01〜12）。CSR署名の検証、登録コード、URL、証明書名、
更新期限、再本人確認、Tailscale未接続。Android実機でのWebView/mTLS・
認証付き署名・画面遷移・VPN接続の確認は別途行う。

## 署名付きAPK

`admin-android-release.yml` はmainの手動実行専用、20分制限。
GitHub Secretsに以下を設定する。ストアアプリの署名鍵と混同しない。

- ADMIN_HOST / STORE_HOST
- ADMIN_ANDROID_KEYSTORE_B64 / ADMIN_ANDROID_KEYSTORE_PASSWORD
- ADMIN_ANDROID_KEY_ALIAS / ADMIN_ANDROID_KEY_PASSWORD

署名・JVM試験・APK作成を実行するワークフローは用意するが、
公開リポジトリのRelease・Actions artifactには管理APKを掲載しない。
管理APKはClaudeが手元で組み立て、運営者との会話で直接渡す。
このPRではワークフロー起動・APKビルド・配布を行わない。
