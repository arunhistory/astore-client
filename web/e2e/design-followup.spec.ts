import { test, expect } from '@playwright/test';

test('W20 メール変更の確認はログイン不要で今のまま動く', async ({ page }) => {
  await page.addInitScript(() =>
    sessionStorage.setItem('wp30-email-change', 'changed@example.test'),
  );
  await page.goto('/account/email/confirm?token=mock-email-change');
  await expect(page.getByText('メールアドレスの変更が完了しました')).toBeVisible();
  await expect(page.getByText('確認が終わったらアプリに戻ってください。')).toBeVisible();
  await page.goto('/account');
  await expect(page).toHaveURL(/\/$/);
});

test('メール変更券期限切れ', async ({ page }) => {
  await page.goto('/account/email/confirm?token=mock-email-expired');
  await expect(page.getByRole('alert')).toContainText('期限が切れました');
});

test('Google画像は同一オリジン', async ({ page }) => {
  for (const path of ['/login']) {
    await page.goto(path);
    const image = page.getByRole('button', { name: 'Google でログイン' }).locator('img');
    await expect(image).toHaveAttribute('src', '/brand/google.svg');
    await expect
      .poll(() => image.evaluate((el: HTMLImageElement) => el.naturalWidth))
      .toBeGreaterThan(0);
  }
});

test('OS不明で非対応表示なし', async ({ browser }) => {
  const context = await browser.newContext({ userAgent: 'Fixture Unknown OS' });
  try {
    const page = await context.newPage();
    await page.goto('/apps/kingdom30');
    await expect(page.getByRole('heading', { name: '30日王国' })).toBeVisible();
    await expect(page.getByText(/この端末（.*）向けの版はありません/)).toHaveCount(0);
  } finally {
    await context.close();
  }
});
