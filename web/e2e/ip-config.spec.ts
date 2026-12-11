import { test, expect } from '@playwright/test';

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('astore-preview-ip-mode', 'true'));
});
test('WP4F-E01 登録停止画面', async ({ page }) => {
  await page.goto('/signup');
  await expect(page.getByText('ただいま新規登録を受け付けていません')).toBeVisible();
  await expect(page.getByRole('button', { name: '登録する' })).toHaveCount(0);
});
test('WP4F-E02 Googleボタンなし', async ({ page }) => {
  await page.goto('/login');
  await expect(page.getByRole('heading', { name: 'ログイン' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Google でログイン' })).toHaveCount(0);
});
test('WP4F-E03 メール停止案内', async ({ page }) => {
  await page.goto('/login?return_to=/account');
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'アカウント設定' })).toBeVisible();
  await expect(
    page.getByRole('status').filter({ hasText: 'メール機能は現在利用できません' }),
  ).toBeVisible();
  await expect(page.getByText('library@example.test / 未確認')).toBeVisible();
  await expect(page.getByRole('button', { name: '確認メール再送' })).toHaveCount(0);
});
