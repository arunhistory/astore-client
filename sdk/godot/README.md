# Godot A Store SDK

Godot 4.2以上。GDScriptのみ。addons/astore_sdk をコピーし、プロジェクト設定→プラグインで有効化。
AStore が自動読み込みされます。

- astore/app_slug：登録済みslug
- astore/base_url：既定 https://153.115.12.103
- astore/version_code：Androidの版コード
- application/config/version：Windowsの版名（3要素）

起動時に自動確認し、check_update() でも確認できます。
update_checked(result: Dictionary) を接続し、show_update_dialog(result) で日本語ダイアログを出します。
24時間以内は再通信しません。通信・解析失敗は error、確認間隔内は skipped を返すことがあります。
Androidでは INTERNET 権限が必要。ストアアプリを開けなければ取得案内に移動します。

試験：`godot --headless --path sdk/godot --script res://tests/run.gd`（8件）。
