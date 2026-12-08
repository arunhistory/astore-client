import { test, expect } from '@playwright/test';
import type { Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
}
async function confirm(page: Page) {
  await page
    .getByRole('dialog', { name: '操作確認' })
    .getByRole('button', { name: '実行' })
    .click();
  const dialog = page.getByRole('dialog', { name: 'TOTP再入力' });
  await expect(dialog).toBeVisible();
  await dialog.getByLabel('TOTP').fill('123456');
  await dialog.getByRole('button', { name: '確認', exact: true }).click();
}
test('WP5-E01 ログイン（TOTP）', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('999999');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('TOTPが不正');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
});
test('WP5-E02 承認→停止→戻す', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.getByRole('link', { name: 'リリース管理' }).first().click();
  await page.getByLabel('対象リリース').selectOption({ label: '2.0.0 / android / testing' });
  await page.getByRole('button', { name: '本番承認', exact: true }).click();
  await confirm(page);
  await expect(page.getByText('状態：rolling')).toBeVisible();
  await expect(page.getByText('段階：5%')).toBeVisible();
  await page.getByRole('button', { name: '停止', exact: true }).click();
  await page.getByRole('dialog', { name: '操作確認' }).getByRole('button', { name: '実行' }).click();
  await expect(page.getByText('状態：halted')).toBeVisible();
  await page.getByRole('button', { name: '戻す', exact: true }).click();
  await page.getByRole('dialog', { name: '操作確認' }).getByRole('button', { name: '実行' }).click();
  await expect(page.getByText('旧版の再取込を開始しました')).toBeVisible();
  await page.getByLabel('対象リリース').selectOption({ label: '1.0.0 / android / superseded' });
  const approve = page.getByRole('button', { name: '本番承認', exact: true });
  await expect(approve).toBeVisible({ timeout: 10000 });
  await approve.click();
  await page.getByRole('dialog', { name: '操作確認' }).getByRole('button', { name: '実行' }).click();
  await expect(page.getByText('状態：live')).toBeVisible();
  await expect(page.getByText('段階：100%')).toBeVisible();
});
test('WP5-E03 チケット返信', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: '問い合わせ', exact: true }).click();
  await page.getByRole('link', { name: '起動しない' }).click();
  await page.getByLabel('返信本文').fill('再起動してください');
  await page.getByRole('button', { name: '返信', exact: true }).click();
  await expect(page.getByText('再起動してください', { exact: true })).toBeVisible();
});
test('WP5-E04 一時制限の解除', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'セキュリティ', exact: true }).click();
  await page.getByLabel('対応メモ').fill('誤検知の確認済み');
  await page.getByRole('button', { name: '一時制限解除' }).click();
  await expect(page.getByText('対応済み：誤検知の確認済み')).toBeVisible();
  await page.getByRole('link', { name: 'アカウント', exact: true }).click();
  await page.getByRole('link', { name: '模擬利用者' }).click();
  await expect(page.getByText(/ダウンロード制限：なし/)).toBeVisible();
});
