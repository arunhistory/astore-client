# 30日王国への組み込み例

addons/astore_sdk をゲームへコピーし、プラグインを有効にします。
astore/app_slug をストアの登録済みslugに、astore/version_code をAndroidの実際の版コードに、
application/config/version をWindowsの版名に合わせます。
kingdom30.gd を起動時のNodeに追加します。通信に失敗してもゲームを続けます。
Android の INTERNET 権限を有効にしてください。

SDK の既定接続先は `https://penaceoc.com` です。
