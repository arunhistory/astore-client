import { expect, test } from '@playwright/test';

test('製品ページはストアアプリとランチャーで開く', async ({ page }) => {
  await page.goto('/apps/kingdom30');
  await expect(page.getByText('Android アプリで開く')).toHaveAttribute(
    'href',
    '/get-app?app=kingdom30',
  );
  await expect(page.getByText('ランチャーで開く')).toHaveAttribute(
    'href',
    'penaceoc://app/kingdom30',
  );
  await expect(page.getByRole('button', { name: /ダウンロード|購入|入手する/ })).toHaveCount(0);
});

test('Web ログインと登録の案内', async ({ page }) => {
  await page.goto('/signup');
  await expect(page.getByText('アカウントはアプリで作れます。')).toBeVisible();
  await expect(page.locator('input[type=password]')).toHaveCount(0);
  await page.goto('/login');
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード').fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('button', { name: 'ログアウト' })).toBeVisible();
});

test('公開ランキングと OS の切り替え', async ({ page }) => {
  await page.goto('/ranking');
  await expect(page.getByRole('heading', { name: 'ランキング' })).toBeVisible();
  await expect(page.locator('.app-row').first()).toBeVisible();
  await page.getByLabel('対応OS').selectOption('windows');
  await page.getByRole('button', { name: '再取得' }).click();
  await expect(page.locator('.app-row').first()).toContainText('Windows');
});

test('メール変更のリンクはアプリに戻る案内を残す', async ({ page }) => {
  await page.goto('/login');
  await expect(page.getByLabel('パスワード')).toBeVisible();
  await page.evaluate(() => {
    const key = 'astore-development-web';
    const state = JSON.parse(sessionStorage.getItem(key) ?? '{}');
    state.user.pending_email = 'updated@example.test';
    state.emailChange = { used: false, expires_at: new Date(Date.now() + 60000).toISOString() };
    sessionStorage.setItem(key, JSON.stringify(state));
  });
  await page.goto('/account/email/confirm?token=mock-email-change');
  await expect(page.getByText('メールアドレスの変更が完了しました')).toBeVisible();
  await expect(page.getByText('確認が終わったらアプリに戻ってください。')).toBeVisible();
});
