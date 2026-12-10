import { test, expect } from '@playwright/test';
import type { Page } from '@playwright/test';
async function login(page: Page, mode: string) {
  await page.addInitScript((value) => sessionStorage.setItem('astore-github-fixture', value), mode);
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
}
test('WP4F-E04 導入済みリポジトリを選択', async ({ page }) => {
  await login(page, 'ready');
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.locator('main article h2 a').first().click();
  await page.getByLabel('GitHubリポジトリ').selectOption('fixture/kingdom');
  await expect(page.getByLabel('GitHubリポジトリ')).toHaveValue('fixture/kingdom');
});
test('WP4F-E05 選択を保存', async ({ page }) => {
  await login(page, 'ready');
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.locator('main article h2 a').first().click();
  await page.getByLabel('GitHubリポジトリ').selectOption('fixture/kingdom');
  await page.getByRole('button', { name: '保存', exact: true }).click();
  await expect(page.getByText('保存しました')).toBeVisible();
  await page.reload();
  await expect(page.getByLabel('GitHubリポジトリ')).toHaveValue('fixture/kingdom');
});
test('WP4F-E06 未導入リポジトリを選択できない', async ({ page }) => {
  await login(page, 'unconfigured');
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.locator('main article h2 a').first().click();
  await expect(page.getByLabel('GitHubリポジトリ').locator('option:not(:disabled)')).toHaveCount(1);
});
