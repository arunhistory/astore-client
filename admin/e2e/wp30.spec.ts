import { expect, test, type Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('link', { name: 'レビュー', exact: true }).first()).toBeVisible();
}

// 21 §20.2 管理画面（Playwright）2 件。
test('WP30-E01 A17 で確認待ちを公開する', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'レビュー', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'レビュー' })).toBeVisible();
  const held = page.locator('[data-review="rv-held"]');
  await expect(held).toContainText('個人情報らしいもの');
  await held.getByRole('button', { name: '公開する' }).click();
  await expect(page.getByText('保存しました')).toBeVisible();
  await expect(page.locator('[data-review="rv-held"]')).toHaveCount(0);
  await page.getByRole('link', { name: 'すべて', exact: true }).click();
  await expect(page.locator('[data-review="rv-held"]')).toContainText('公開中');
});

test('WP30-E02 A20 の一覧から詳細へ', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'クラッシュ', exact: true }).first().click();
  await page.getByRole('link', { name: 'NullPointerException' }).click();
  await expect(page.getByRole('heading', { name: '30日王国 のクラッシュ' })).toBeVisible();
  await expect(page.getByText('at kingdom.Main.start')).toBeVisible();
  await page.getByRole('button', { name: '閉じる' }).click();
  await expect(page.getByRole('button', { name: '開き直す' })).toBeVisible();
});
