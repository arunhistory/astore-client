import { test, expect, type Page } from '@playwright/test';

async function apps(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
}

test('WP13C-E01 段階公開から全員公開', async ({ page }) => {
  await apps(page);
  await page.getByRole('link', { name: 'リリース管理' }).first().click();
  await page.getByLabel('対象リリース').selectOption({ label: '2.0.0 / Android / テスト配信中' });
  await page.getByRole('button', { name: '本番承認', exact: true }).click();
  const dialog = page.getByRole('dialog', { name: '操作確認' });
  await expect(dialog.getByLabel('承認後すぐ全員に公開する')).not.toBeChecked();
  await dialog.getByRole('button', { name: '実行' }).click();
  await expect(page.getByText('状態：段階公開中')).toBeVisible();
  await page.getByRole('button', { name: '今すぐ全員に公開' }).click();
  await expect(dialog.getByText('この版を今すぐ全員に配ります')).toBeVisible();
  await dialog.getByRole('button', { name: '実行' }).click();
  await expect(page.getByText('状態：公開中')).toBeVisible();
  await expect(page.getByText('段階：100%')).toBeVisible();
  await expect(page.getByRole('button', { name: '今すぐ全員に公開' })).toHaveCount(0);
});

test('WP13C-E02 公開状態の選択肢を日本語で表示', async ({ page }) => {
  await apps(page);
  await page.locator('article h2 a').first().click();
  const state = page.getByLabel('公開状態');
  await expect(state.locator('option')).toHaveText(['下書き', '予告中', '公開', '非公開']);
  await state.selectOption({ label: '非公開' });
  await expect(state).toHaveValue('hidden');
});
