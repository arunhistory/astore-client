import { test, expect, type Page } from '@playwright/test';

const appPath = '/app-login?state=' + 'A'.repeat(43) + '&challenge=' + 'A'.repeat(43);
async function login(page: Page, path: string) {
  await page.goto(path);
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
}

test.describe('Androidブラウザ', () => {
  test.use({ userAgent: 'Mozilla/5.0 (Linux; Android 15)' });
  test('WP4E-E01 Androidホームは案内', async ({ page }) => {
    await page.goto('/');
    await expect(page).toHaveURL(/\/get-app$/);
    await expect(page.getByRole('button', { name: 'A Store アプリをダウンロード' })).toBeEnabled();
  });
  test('WP4E-E03 再設定は除外', async ({ page }) => {
    await page.goto('/reset');
    await expect(page).toHaveURL(/\/reset$/);
    await expect(page.getByRole('heading', { name: /パスワード/ })).toBeVisible();
  });
  test('WP4E-E04 W17はログイン後に戻る', async ({ page }) => {
    await login(page, appPath);
    await expect(page).toHaveURL(/\/app-login\?state=/);
    await expect(page.getByText(/library@example.test.*でログインしますか/)).toBeVisible();
  });
  test('WP4E-E05 W17ログインはアプリへの遷移を要求', async ({ page, context }) => {
    await login(page, appPath);
    await expect(page.getByRole('heading', { name: 'A Store アプリへログイン' })).toBeVisible();
    const session = await context.newCDPSession(page);
    await session.send('Page.enable');
    const navigation = new Promise<string>((resolve) => {
      session.on('Page.frameRequestedNavigation', (event) => {
        if (event.url.startsWith('astore://')) resolve(event.url);
      });
    });
    await page.getByRole('button', { name: 'ログイン', exact: true }).click();
    expect(await navigation).toMatch(/^astore:\/\/login\?code=[A-Za-z0-9_-]{43}&state=A{43}$/);
    await session.detach();
  });
});

test('WP4E-E02 iPhoneは未対応', async ({ browser }) => {
  const context = await browser.newContext({ userAgent: 'Mozilla/5.0 (iPhone)' });
  try {
    const page = await context.newPage();
    await page.goto('/');
    await expect(page).toHaveURL(/\/get-app$/);
    await expect(
      page.getByText('iPhone には対応していません。パソコンからご利用ください'),
    ).toBeVisible();
  } finally {
    await context.close();
  }
});
test('WP4E-E06 PC詳細にQR、Android直接配布なし', async ({ page }) => {
  await login(page, '/login?return_to=/apps/kingdom30');
  await expect(page.getByRole('button', { name: 'Windows をダウンロード' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Android にダウンロード' })).toHaveCount(0);
  const image = page.getByRole('img', { name: 'A Store アプリ入手用 QR コード' });
  await expect(image).toHaveAttribute('src', /^data:image\/png;base64,/);
});
