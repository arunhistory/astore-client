import { test, expect } from '@playwright/test';

test.beforeEach(async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('astore-preview-ip-mode', 'true'));
});
test('WP4F-E02 Googleボタンなし', async ({ page }) => {
  await page.goto('/login');
  await expect(page.getByRole('heading', { name: 'ログイン' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Google でログイン' })).toHaveCount(0);
});
test('WP4F-E03 メール停止案内', async ({ page }) => {
  await page.goto('/reset/confirm?token=mock-reset');
  await expect(page.getByRole('status')).toContainText('メール機能は現在利用できません');
  await expect(page.getByRole('button', { name: '送信' })).toHaveCount(0);
});
