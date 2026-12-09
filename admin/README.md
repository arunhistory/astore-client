# 管理コンソール（WP5）

Node.js 22を使用します。

```sh
npm ci
npm run format
npm run format:check
npm run lint
npm run check
npm test
npx playwright install chromium
npm run test:e2e
npm run build
```

開発は `npm run dev`（mockモード）を実行し、
/admin/login を開きます。
本番ビルドは `npm run build` の通常モードを使用し、mockモードのビルドは拒否します。
モックのバンドル混入を検出した場合にもビルドを拒否します。

API契約の正本はサーバー側の詳細API仕様書です。
モックは開発専用の架空データのみを使用します。
ブラウザのMSWでは実サーバーのHttpOnlyセッションCookieを発行できないため、
開発モードのセッション状態はタブ内のsessionStorageで模擬しています。
CSRF Cookieは名前・Path・SameSiteを実装に合わせています。
本番のCookie属性と認証・認可は段B・Cの実サーバーで検証してください。

依存関係はコミット済みの package-lock.json に従って npm ci で復元します。
変更を加えた後は上記の整形・静的検査・テスト・ビルドを実行してください。
