# A Store SDK

第1段階の更新確認専用。アカウント認証・権利確認・課金は含めません。

- [Godot](godot/README.md)：Godot 4.2以上、GDScript
- [Kotlin](kotlin/README.md)：Androidライブラリ
- [30日王国の例](godot/example/README.md)

サーバーのSDK API（設計書12 §4）を使用します。

公開 API の既定接続先は `https://penaceoc.com` です。

## PenACE サービス（SDK 2.0）

ゲームから、ストアアプリ（Android）やランチャー（Windows）を通して次のものを使えます。

| 使えるもの | Kotlin（`com.arunhistory.penace.sdk`） | Godot（`PenaceServicesClient`） |
|---|---|---|
| ライセンス | `Connection.license()` | `get_license()` → `license_result` |
| アカウントの券 | `Connection.accountToken()` | `get_account_token()` → `account_token_result` |
| 更新の確認 | `Connection.checkUpdate()` | `check_update()` → `update_result` |
| 実績 | `unlockAchievement`・`achievements` | `unlock_achievement`・`list_achievements` → `achievement_result` |
| ランキング | `submitScore`・`leaderboard` | `submit_score`・`get_leaderboard` → `leaderboard_result` |
| アプリ内課金 | `products`・`purchase`・`owned`・`balance`・`spend` | `get_products`・`purchase`・`get_owned`・`get_balance`・`spend` |
| サブスク（ストアアプリが apiVersion 4 以上） | `plans`・`subscribe`・`subscriptions` | `get_plans`・`subscribe`・`get_subscriptions`（Android だけ） |
| 問い合わせ | `PenaceSupport.openInquiry` | `open_inquiry()` |
| クラッシュ | `PenaceCrash.install`（次の起動で送る） | 自動（前回正常に終われなかったとき） |

- Kotlin：`PenaceServices.connect(context)` で繋ぎ、使い終わったら `close()`。Android 8.0 未満は `Unsupported`。
- Godot（Android）：`sdk/godot/android-plugin` で `./gradlew copyToAddon` を実行すると、AAR が `addons/penace_services/bin/` に入ります。アドオン「PenaceServices」を有効にし、`ProjectSettings` に `penace_services/slug` を入れてください。
- Godot（Windows）：ランチャーから起動したときだけ動きます（`PENACE_SERVICES_URL`・`PENACE_LAUNCH_TOKEN`）。それ以外の環境では、すべて `{"code": "unsupported"}` が返ります。
- サブスクは、`subscriptions` が返した `feature` だけで機能を開けてください。起動のたびと、ストアから戻ったときに呼びます。通信できないときは前に確かめた分が期限（最長 7 日）まで返ります。申し込みの画面・解約・お試しの日数はストアアプリが受け持つので、アプリの側では作りません。ストアアプリが古いと `StoreTooOld`（`store_too_old`）が返ります。
- `spend` の `request_id` は呼ぶ側で 1 回だけ作り、つなぎ直しても同じ値を渡してください（二重に減りません）。

**無料アプリは、ライセンスの結果で遊べなくしてはいけません。** ブラウザから APK だけを入れた人など、入手の記録が無い人は `not_entitled` になります。

## 運営用アカウント（`sdk/java/PenaceStaff.java`）

自社アプリの有料・広告の制限を、PenACE.oc の運営用アカウントのときだけ外すための部品です。このファイル 1 つを写して使います。決まりと入れ方は astore-server の `docs/28_運営用アカウントの入れ方.md`。
