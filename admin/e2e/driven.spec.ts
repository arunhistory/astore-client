import { expect, test, type Page } from '@playwright/test';

async function open(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await page.getByRole('link', { name: 'ホームと表示', exact: true }).first().click();
  await expect(page.getByRole('heading', { name: 'ホームと表示' })).toBeVisible();
}

test('WP4G-E02 並べ替えを保存', async ({ page }) => {
  await open(page);
  await page.getByRole('button', { name: '区画 2 を上へ' }).click();
  await page.getByRole('button', { name: '区画を保存' }).click();
  await page.getByRole('button', { name: '確定' }).click();
  await expect(page.getByText('保存しました')).toBeVisible();
  await page.reload();
  await expect(page.getByLabel('見出し').first()).toHaveValue('新着');
});
test('WP4G-E03 件数の入力誤り', async ({ page }) => {
  await open(page);
  await page.getByLabel('件数').first().fill('21');
  await page.getByRole('button', { name: '区画を保存' }).click();
  await expect(page.getByText('5〜20件で指定してください')).toBeVisible();
  await expect(page.getByRole('alertdialog')).toHaveCount(0);
});
test('WP4G-E04 空の文言で既定に戻す', async ({ page }) => {
  await open(page);
  const field = page.getByLabel('home.title', { exact: true });
  await field.fill('新タイトル');
  await page.getByRole('button', { name: '設定を保存' }).click();
  await page.getByRole('button', { name: '確定' }).click();
  await expect(page.getByText('保存しました')).toBeVisible();
  await field.fill('');
  await page.getByRole('button', { name: '設定を保存' }).click();
  await page.getByRole('button', { name: '確定' }).click();
  await expect(page.getByText('保存しました')).toBeVisible();
  await page.reload();
  await expect(field).toHaveValue('');
  const texts = await page.evaluate(
    () => JSON.parse(sessionStorage.getItem('astore-driven-config')!).texts,
  );
  expect(texts).not.toHaveProperty('home.title');
});
test('WP4G-E05 メンテナンス開始確認', async ({ page }) => {
  await open(page);
  await page.getByLabel('メンテナンス', { exact: true }).check();
  await page.getByRole('button', { name: '設定を保存' }).click();
  await expect(page.getByRole('alertdialog')).toContainText('メンテナンスをオンにしますか？');
  await page.getByRole('button', { name: 'キャンセル' }).click();
  await page.reload();
  await expect(page.getByLabel('メンテナンス', { exact: true })).not.toBeChecked();
});
