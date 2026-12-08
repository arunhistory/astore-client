# 管理コンソール（WP5）

Node.js 22を使用します。

```sh
npm install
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

今回の環境では npm registry への接続が EAI_AGAIN で失敗したため、
Prettier・ESLint・型検査・Vitest・Playwright・本番ビルドは未実行です。
依存ロックファイルも未生成です。レビュー時に上記の手順で確認してください。
