# ブランド素材（A Store）

| ファイル | 用途 |
|---|---|
| `astore-logo.svg` | **サイト・アプリ内で使うロゴ**（透過）。上部バー、ログイン画面など |
| `astore-logo-{1024,512,256}.png` | 同じロゴの PNG（SVG が使えない所だけ） |
| `astore-icon.svg` | **アプリアイコン**（濃紺の正方形つき）。favicon（SVG） |
| `astore-icon-{1024,512,192}.png` | アイコンの PNG（Web アプリのマニフェスト 192・512、ストア掲載 1024） |
| `astore-icon-180.png` | apple-touch-icon |
| `astore-icon-{48,32}.png`・`favicon.ico` | 古いブラウザ向け favicon |

- Android の起動アイコンは `android/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`（枠に合わせて切り抜かれる形。背景は濃紺、絵は `astore-icon.svg` から）。四角い PNG を直接指定しない：白い丸の中に小さく出てしまう。
- 色は 3 色だけ：青 `#006CFB`、濃紺 `#01020E`、白 `#FFFFFF`。
- 色・形・縦横比を変えない。影や枠を足さない。
- 元画像は ChatGPT の画像生成、SVG 化と整形は Claude（3 色に正規化して輪郭をトレース）。
