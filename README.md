# astore-client

ある〜ん自作アプリ専用ストア（仮称 A Store）のクライアント側。

| フォルダ | 内容 | 段階 |
|---|---|---|
| `web/` | Web 版ストア（＝PC 版。Windows・Mac のブラウザで使う） | 第1段階 |
| `admin/` | 管理コンソールの画面（`/admin` に配置） | 第1段階 |
| `sdk/` | 共通 SDK（Rust 中心部品＋Godot・Kotlin 向け） | 第1.5段階 |
| `android/` | Android 版ストアアプリ（Kotlin ＋ Rust） | 第2段階 |

- 設計書の正本は非公開の `arunhistory/astore-server` の `docs/`。
- 実装担当は **最初に [docs/RULES.md](docs/RULES.md) を読むこと**。

## ライセンス

公開していますが **オープンソースではありません**。All Rights Reserved（[LICENSE](LICENSE)）。
