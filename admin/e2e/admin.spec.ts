import {test,expect} from '@playwright/test';
test('WP5-E01 ログイン（TOTP）',async({page})=>{await page.goto('/admin/login');await page.getByLabel('メール').fill('mock@example.test');await page.getByLabel('パスワード').fill('dummy-not-a-real-password');await page.getByLabel('TOTP').fill('123456');await page.getByRole('button',{name:'ログイン',exact:true}).click();await expect(page).toHaveURL(/\/admin\/$/);await expect(page.getByRole('heading',{name:'ダッシュボード'})).toBeVisible()});
test.fixme('WP5-E02 承認→停止→戻す：API応答契約待ち',async({page})=>{await page.goto('/admin/releases')});
test.fixme('WP5-E03 チケット返信：API応答契約待ち',async({page})=>{await page.goto('/admin/tickets')});
test.fixme('WP5-E04 一時制限の解除：API応答契約待ち',async({page})=>{await page.goto('/admin/security')});