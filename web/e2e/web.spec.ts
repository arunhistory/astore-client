import { test, expect } from '@playwright/test';

async function login(page: import('@playwright/test').Page, destination: string) {
  await page.goto('/login?return_to=' + encodeURIComponent(destination));
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page).toHaveURL(new RegExp(destination + '$'));
}
test('WP4-E01 登録→確認→入手→ダウンロード', async ({ page }) => {
  await page.goto('/signup');
  await page.getByLabel('メール', { exact: true }).fill('signup@example.test');
  await page.getByLabel('表示名').fill('模擬登録');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-new-pass');
  await page.getByLabel('生年').selectOption('1990');
  await page.getByLabel('生月').selectOption('01');
  await page.getByLabel('生日').selectOption('01');
  await page.getByLabel('性別', { exact: true }).selectOption('none');
  await page.getByLabel('利用規約に同意', { exact: true }).check();
  await page.getByLabel('プライバシーポリシーに同意').check();
  await page.getByRole('button', { name: '登録する' }).click();
  await expect(page.getByText('確認メールを送信しました。', { exact: false })).toBeVisible();
  await page.goto('/verify?token=mock-verify');
  await expect(page.getByText('メール確認が完了しました')).toBeVisible();
  await page.goto('/apps/kingdom30');
  await expect(page.locator('main').getByText('ゲーム', { exact: false })).toBeVisible();
  const acquire = page.getByRole('button', { name: '入手する' });
  await expect(acquire).toHaveCount(1);
  await acquire.click();
  const button = page.getByRole('button', { name: 'Windows をダウンロード' });
  await expect(button).toBeVisible();
  await expect(page.getByRole('button', { name: 'Android にダウンロード' })).toHaveCount(0);
  await expect(acquire).toHaveCount(0);
  const download = page.waitForEvent('download');
  await button.click();
  expect((await download).suggestedFilename()).toBe('astore-mock.txt');
});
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
test('WP4-E04 ライブラリ', async ({ page }) => {
  await login(page, '/library');
  await expect(page.getByRole('link', { name: '30日王国' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Windows をダウンロード' })).toBeVisible();
});
test('WP4-E05 アカウント削除予約', async ({ page }) => {
  await login(page, '/account');
  await page.getByLabel('再認証パスワード').fill('fixture-only-pass');
  await page.getByLabel('削除予約の内容を確認しました').check();
  await page.getByRole('button', { name: '削除を予約する' }).click();
  await page.getByLabel('確認コード').fill('123456');
  await page.getByRole('button', { name: '確認する', exact: true }).click();
  await expect(page.getByRole('status')).toContainText('再認証しました');
  await page.getByRole('button', { name: '削除を予約する' }).click();
  await expect(page.getByText('削除予約済み：', { exact: false })).toBeVisible();
  await page.getByRole('button', { name: '削除予約を取り消す' }).click();
  await expect(page.getByRole('button', { name: '削除を予約する' })).toBeVisible();
});
test('WP4-E06 問い合わせでFAQ候補表示', async ({ page }) => {
  await page.goto('/contact');
  await page.getByLabel('メール', { exact: true }).fill('guest@example.test');
  await page.getByLabel('件名').fill('ログイン');
  await page.getByLabel('本文', { exact: true }).fill('ログインできません');
  await page.getByRole('button', { name: 'FAQ候補を確認' }).click();
  await expect(page.getByRole('link', { name: 'ログインできない場合' })).toBeVisible();
  await page.getByRole('button', { name: 'はい', exact: true }).click();
  await expect(page.getByText('問い合わせは送信していません。', { exact: false })).toBeVisible();
});

test('WP4D-E01 360px ホーム・詳細・ライブラリ（PC UA）', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page, '/library');
  for (const path of ['/', '/apps/kingdom30', '/library']) {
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
  await login(page, '/library');
  for (const path of ['/', '/apps/kingdom30', '/library', '/notices', '/account']) {
    await page.goto(path);
    await expect(page.locator('main')).not.toContainText(/T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z/);
  }
});

test('WP4D-X-ARCH Windows x64 のみ配布、Android は案内', async ({ page }) => {
  await login(page, '/apps/kingdom30');
  await expect(
    page.getByRole('button', { name: 'Windows をダウンロード', exact: true }),
  ).toHaveCount(1);
  await expect(
    page.getByRole('button', { name: 'Android にダウンロード', exact: true }),
  ).toHaveCount(0);
  await expect(
    page.getByRole('button', { name: /Mac.*ダウンロード|iPhone.*ダウンロード/ }),
  ).toHaveCount(0);
  await expect(page.getByText('Windows 10／11（64 ビット）', { exact: false })).toBeVisible();
  const request = page.waitForRequest(
    (r) => r.url().endsWith('/v1/downloads') && r.method() === 'POST',
  );
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Windows をダウンロード', exact: true }).click();
  expect((await request).postDataJSON()).toEqual({
    release_file_id: '00000000-0000-4000-8000-000000000003',
  });
  await download;
  await page.goto('/apps/wanwan-everyday');
  await expect(page.getByRole('button', { name: '入手する', exact: true })).toHaveCount(0);
  await expect(page.getByRole('img', { name: 'PenACE.oc アプリ入手用 QR コード' })).toBeVisible();
  await expect(
    page.getByRole('button', { name: 'Android にダウンロード', exact: true }),
  ).toHaveCount(0);
  await expect(
    page.getByRole('button', { name: 'Windows をダウンロード', exact: true }),
  ).toHaveCount(0);
});
