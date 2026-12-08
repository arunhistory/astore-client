import {test,expect} from '@playwright/test';
test.fixme('WP4-E01 登録→確認→入手→ダウンロード：規約ID・ダウンロードIDの契約待ち',async({page})=>{await page.goto('/signup');await expect(page.getByRole('heading',{name:'新規登録'})).toBeVisible()});
test('WP4-E02 ログイン失敗表示',async({page})=>{await page.goto('/login');await page.getByLabel('メール').fill('unknown@example.test');await page.getByLabel('パスワード').fill('not-a-real-password');await page.getByRole('button',{name:'ログイン',exact:true}).click();await expect(page.getByRole('alert')).toContainText('違います')});
test.fixme('WP4-E03 混雑時の自動再試行表示：ダウンロード契約待ち',async({page})=>{await page.goto('/apps/kingdom30');await expect(page.getByRole('heading',{name:'30日王国'})).toBeVisible()});
test.fixme('WP4-E04 ライブラリ：登録契約待ち',async({page})=>{await page.goto('/library');await expect(page).toHaveURL(/login/)});
test.fixme('WP4-E05 アカウント削除予約：応答形式待ち',async({page})=>{await page.goto('/account');await expect(page).toHaveURL(/login/)});
test.fixme('WP4-E06 FAQ候補：応答形式待ち',async({page})=>{await page.goto('/contact');await expect(page.getByRole('button',{name:'FAQ候補を確認'})).toBeVisible()});