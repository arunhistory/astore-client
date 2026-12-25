import { test, expect, type Page } from '@playwright/test';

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
    await expect(
      page.getByRole('button', { name: 'PenACE.oc アプリをダウンロード' }),
    ).toBeEnabled();
  });
  test('WP4E-E03 再設定は除外', async ({ page }) => {
    await page.goto('/reset');
    await expect(page).toHaveURL(/\/reset$/);
    await expect(page.getByRole('heading', { name: /パスワード/ })).toBeVisible();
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
  await expect(page.getByRole('link', { name: 'ランチャーで開く' })).toHaveAttribute(
    'href',
    'penaceoc://app/kingdom30',
  );
  await expect(page.getByRole('button', { name: /ダウンロード/ })).toHaveCount(0);
  const image = page.getByRole('img', { name: 'PenACE.oc アプリ入手用 QR コード' });
  await expect(image).toHaveAttribute('src', /^data:image\/png;base64,/);
});

test('WP4E-E07 PC詳細のQRはOS別情報のAndroid行だけにある', async ({ page }) => {
  await login(page, '/login?return_to=/apps/kingdom30');
  const osInfo = page.getByRole('region', { name: 'OS 別の情報' });
  const android = osInfo.locator('.os-info-row').filter({
    has: page.locator('summary').getByText('Android', { exact: true }),
  });
  const qrName = 'PenACE.oc アプリ入手用 QR コード';
  const qr = android.getByRole('img', { name: qrName });
  await expect(qr).toBeVisible();
  await expect(qr).toHaveCSS('width', '96px');
  await expect(qr).toHaveCSS('height', '96px');
  await expect(android.getByRole('link', { name: '入手方法' })).toHaveAttribute(
    'href',
    '/get-app?app=kingdom30',
  );
  await expect(page.getByRole('img', { name: qrName })).toHaveCount(1);
  await expect(page.locator('.download-actions').getByRole('img', { name: qrName })).toHaveCount(0);
  await expect(page.locator('.download-actions')).not.toContainText(
    'PenACE.oc アプリから入手できます',
  );
});

test('WP4E-E08 iPhoneの案内は未対応の文だけ', async ({ browser }) => {
  const context = await browser.newContext({ userAgent: 'Mozilla/5.0 (iPhone)' });
  try {
    const page = await context.newPage();
    await page.goto('/get-app');
    const guide = page.locator('.store-guide');
    await expect(
      guide.getByRole('heading', { level: 1, name: 'PenACE.oc', exact: true }),
    ).toBeVisible();
    await expect(
      guide.getByText('iPhone には対応していません。パソコンからご利用ください'),
    ).toBeVisible();
    await expect(guide).not.toContainText(/Android|SHA-256/);
    await expect(guide.getByRole('button')).toHaveCount(0);
    await expect(guide.getByRole('img', { name: 'PenACE.oc アプリ入手用 QR コード' })).toHaveCount(
      0,
    );
  } finally {
    await context.close();
  }
});

test('WP4E-E09 パソコンでもストアアプリの APK をダウンロードできる（2026-12-25）', async ({
  page,
}) => {
  await page.goto('/get-app');
  const button = page.getByRole('button', { name: 'PenACE.oc アプリをダウンロード' });
  await expect(button).toBeEnabled();
  await expect(page.getByRole('img', { name: 'PenACE.oc アプリ入手用 QR コード' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Android アプリの入手方法' })).toHaveCount(0);
  const download = page.waitForResponse(
    (r) => r.url().includes('/v1/store-app/download') && r.request().method() === 'POST',
  );
  await button.click();
  expect((await download).status()).toBe(200);
  await page.goto('/');
  await expect(
    page.locator('.home-hero').getByRole('button', { name: 'PenACE.oc アプリをダウンロード' }),
  ).toBeEnabled();
  await expect(
    page.locator('.home-hero').getByRole('link', { name: '入れ方を見る' }),
  ).toHaveAttribute('href', '/get-app');
});
