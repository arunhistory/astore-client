import { expect, test } from '@playwright/test';

test('WP40-E01 A23 の注文を返金する（理由とメモが要る・TOTP）', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await page.getByRole('link', { name: '注文', exact: true }).first().click();
  await page.getByRole('link', { name: '30日王国／本編' }).click();
  await page.getByRole('button', { name: '返金する' }).click();
  const submit = page.locator('form').getByRole('button', { name: '返金する' });
  await expect(submit).toBeDisabled();
  await page.getByLabel('理由（必須）').selectOption('double_charge');
  await page.getByLabel('メモ（必須）').fill('二重に引き落とされた');
  await page.getByLabel('止める（取り上げる）').check();
  await expect(submit).toBeEnabled();
  await submit.click();
  await expect(page.getByText('返金しました')).toBeVisible();
  await expect(page.getByText('返金済み')).toBeVisible();
});

test('WP40-E02 A24 に突き合わせの差が出る', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await page.getByRole('link', { name: '売上', exact: true }).first().click();
  await expect(page.getByText('2026-12-22：差 1 件')).toBeVisible();
  await expect(page.getByText('pnffff：こちら 記録なし ／ fincode CAPTURED ¥100')).toBeVisible();
});
