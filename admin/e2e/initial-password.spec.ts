import { test, expect } from '@playwright/test';
test('アカウントを作ると初回パスワードが1回だけ出て、発行し直せる', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
  await page.getByRole('link', { name: 'アカウント', exact: true }).click();
  await page.getByLabel('メールの @ の前').fill('New.One');
  await expect(page.getByText('アドレス：new.one@store.example')).toBeVisible();
  await page.getByLabel('表示名', { exact: true }).fill('新しい人');
  await page.getByRole('button', { name: '運営用アカウントを作る' }).click();
  await expect(page.getByText('mock-pass-0001', { exact: true })).toBeVisible();
  await page.getByRole('link', { name: 'アカウント詳細を開く' }).click();
  await expect(page.getByText('new.one@store.example')).toBeVisible();
  await expect(page.getByText(/発行済み/)).toBeVisible();
  await expect(page.getByText('mock-pass-0001', { exact: true })).toHaveCount(0);
  page.on('dialog', (d) => d.accept());
  await page.getByRole('button', { name: '運営用を外す' }).click();
  await page.getByRole('button', { name: '運営用にする' }).click();
  await expect(page.getByRole('button', { name: '運営用を外す' })).toBeVisible();
  await page.getByRole('button', { name: '初回パスワードを発行し直す' }).click();
  await expect(page.getByText('mock-pass-0002', { exact: true })).toBeVisible();
});

test('クリップボードの許可が無くてもコピーできる（管理アプリの中）', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText: () => Promise.reject(new Error('denied')) },
    });
    document.addEventListener('copy', () => {
      const box = document.activeElement as HTMLTextAreaElement;
      (window as unknown as { copied: string }).copied = box.value.slice(
        box.selectionStart,
        box.selectionEnd,
      );
    });
  });
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await page.getByRole('link', { name: 'アカウント', exact: true }).click();
  await page.getByLabel('メールの @ の前').fill('copy.test');
  await page.getByLabel('表示名', { exact: true }).fill('写す人');
  await page.getByRole('button', { name: '運営用アカウントを作る' }).click();
  await page.getByRole('button', { name: '渡す文をコピー' }).click();
  await expect(page.getByText('渡す文をコピーしました')).toBeVisible();
  const copied = await page.evaluate(() => (window as unknown as { copied: string }).copied);
  expect(copied).toContain('copy.test@store.example');
  expect(copied).toMatch(/初回パスワード：mock-pass-\d+/);
});
