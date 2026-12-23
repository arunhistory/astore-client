import { test, expect } from '@playwright/test';

async function login(page: import('@playwright/test').Page, destination: string) {
  await page.goto('/login?return_to=' + encodeURIComponent(destination));
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page).toHaveURL(new RegExp(destination + '$'));
}
test('WP4-E02 ログイン失敗表示', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('メール', { exact: true }).fill('unknown@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('wrong-fixture');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('違います');
});
test('WP4-E03 混雑時の自動再試行表示', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('メール', { exact: true }).fill('busy@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('status')).toContainText('自動で再試行します');
  await expect(page.getByRole('alert')).toContainText('違います');
});

test('WP4D-E01 360px ホーム・詳細・ほしいもの（PC UA）', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page, '/me/lists');
  for (const path of ['/', '/apps/kingdom30', '/me/lists']) {
    await page.goto(path);
    await expect(page.locator('main')).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
      360,
    );
  }
});
test('WP4D-E02 スマホナビ', async ({ page }) => {
  await page.setViewportSize({ width: 899, height: 800 });
  await page.goto('/');
  await expect(page.getByRole('navigation', { name: '下部ナビゲーション' })).toBeVisible();
  await expect(page.locator('.side-nav')).toBeHidden();
});
test('WP4D-E03 PCナビ', async ({ page }) => {
  await page.setViewportSize({ width: 900, height: 800 });
  await page.goto('/');
  await expect(page.getByRole('navigation', { name: 'サイドナビゲーション' })).toBeVisible();
  await expect(page.locator('.bottom-nav')).toBeHidden();
});
test('WP4D-E04 ISO日付を表示しない', async ({ page }) => {
  await login(page, '/me/lists');
  for (const path of ['/', '/apps/kingdom30', '/me/lists', '/notices', '/ranking']) {
    await page.goto(path);
    await expect(page.locator('main')).not.toContainText(/T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z/);
  }
});

test('WP4D-X-ARCH Windows は x64 の案内とランチャーだけ、Android は案内', async ({ page }) => {
  await login(page, '/apps/kingdom30');
  await expect(page.getByRole('button', { name: /ダウンロード/ })).toHaveCount(0);
  await expect(page.getByText('Windows 10／11（64 ビット）', { exact: false })).toBeVisible();
  await expect(page.getByRole('link', { name: 'ランチャーで開く' })).toHaveCount(1);
  await page.goto('/apps/wanwan-everyday');
  await expect(page.getByRole('button', { name: '入手する', exact: true })).toHaveCount(0);
  await expect(page.getByRole('img', { name: 'PenACE.oc アプリ入手用 QR コード' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'ランチャーで開く' })).toHaveCount(0);
});
