import { test, expect } from '@playwright/test';

test('存在しない管理アプリは404画面と通常ナビを表示', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
  await page.goto('/admin/apps/missing-app');
  await expect(page.getByRole('heading', { name: 'ページが見つかりません' })).toBeVisible();
  await expect(page.locator('.error-card')).toContainText('404');
  await expect(page.getByRole('navigation', { name: 'サイドナビゲーション' })).toBeVisible();
  await page.getByRole('link', { name: 'ホームへ戻る' }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
});
