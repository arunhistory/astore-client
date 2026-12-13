import { test, expect, type Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/login?return_to=/account');
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page).toHaveURL(/\/account$/);
}

async function google(page: Page) {
  await page.goto('/signup');
  await page.getByRole('button', { name: 'Google でログイン' }).click();
  await expect(page).toHaveURL(/\/signup\/google$/);
}

async function changeEmail(page: Page) {
  await login(page);
  await page.getByLabel('再認証パスワード').fill('fixture-only-pass');
  await page.getByLabel('新メール').fill('changed@example.test');
  await page.getByRole('button', { name: 'メール変更', exact: true }).click();
  await page.getByLabel('確認コード').fill('123456');
  await page.getByRole('button', { name: '確認する', exact: true }).click();
  await expect(page.getByRole('status')).toContainText('再認証しました');
  await page.getByRole('button', { name: 'メール変更', exact: true }).click();
  await expect(page.getByText('確認待ち：changed@example.test')).toBeVisible();
}

test('Google登録成功', async ({ page }) => {
  await google(page);
  await expect(page.getByLabel('表示名')).toHaveValue('Google模擬利用者');
  await page.getByLabel('生年').selectOption('1990');
  await page.getByLabel('生月').selectOption('01');
  await page.getByLabel('生日').selectOption('01');
  await page.getByLabel('性別', { exact: true }).selectOption('none');
  await page.getByLabel('利用規約に同意', { exact: true }).check();
  await page.getByLabel('プライバシーポリシーに同意').check();
  await page.getByLabel('宣伝メールを受け取る').check();
  await page.getByRole('button', { name: '登録する' }).click();
  await expect(page).toHaveURL(/\/account$/);
  await expect(page.getByLabel('宣伝メールを受け取る')).toBeChecked();
});

test('Google登録期限切れ', async ({ page }) => {
  await google(page);
  await expect(page.getByLabel('表示名')).toBeVisible();
  await page.evaluate(() => {
    const key = 'astore-development-web';
    const state = JSON.parse(sessionStorage.getItem(key)!);
    state.googlePending.expires_at = new Date(0).toISOString();
    sessionStorage.setItem(key, JSON.stringify(state));
  });
  await page.reload();
  await expect(page.getByRole('button', { name: 'もう一度 Google でログイン' })).toBeVisible();
});

test('Google登録同意なし', async ({ page }) => {
  await google(page);
  await page.getByLabel('生年').selectOption('1990');
  await page.getByLabel('生月').selectOption('01');
  await page.getByLabel('生日').selectOption('01');
  await page.getByLabel('性別', { exact: true }).selectOption('none');

  await page.getByRole('button', { name: '登録する' }).click();
  await expect(page.getByRole('alert')).toContainText('規約への同意');
  await expect(page).toHaveURL(/\/signup\/google$/);
});

test('メール変更確定はログイン不要', async ({ page }) => {
  await changeEmail(page);
  await page.getByRole('button', { name: 'ログアウト', exact: true }).last().click();
  await expect(page).toHaveURL(/\/$/);
  await page.goto('/account/email/confirm?token=mock-email-change');
  await expect(page.getByText('メールアドレスの変更が完了しました')).toBeVisible();
  await page.goto('/account');
  await expect(page).toHaveURL(/\/login/);
});

test('メール変更券期限切れ', async ({ page }) => {
  await page.goto('/account/email/confirm?token=mock-email-expired');
  await expect(page.getByRole('alert')).toContainText('期限が切れました');
});

test('確認待ちアドレス表示', async ({ page }) => {
  await changeEmail(page);
  await page.reload();
  await expect(page.getByText('確認待ち：changed@example.test')).toBeVisible();
  await expect(page.getByText('library@example.test / 確認済み')).toBeVisible();
});

test('Google画像は同一オリジン', async ({ page }) => {
  for (const path of ['/login', '/signup']) {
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

test('確認メール429はサーバー文言をそのまま表示', async ({ page }) => {
  await page.goto('/signup');
  await page.getByLabel('メール', { exact: true }).fill('resend@example.test');
  await page.getByLabel('表示名').fill('再送確認');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-new-pass');
  await page.getByLabel('生年').selectOption('1990');
  await page.getByLabel('生月').selectOption('01');
  await page.getByLabel('生日').selectOption('01');
  await page.getByLabel('性別', { exact: true }).selectOption('none');
  await page.getByLabel('利用規約に同意', { exact: true }).check();
  await page.getByLabel('プライバシーポリシーに同意').check();
  await page.getByRole('button', { name: '登録する' }).click();
  await page.getByRole('link', { name: 'アカウントへ' }).click();
  await page.evaluate(() => {
    const key = 'astore-development-web';
    const state = JSON.parse(sessionStorage.getItem(key)!);
    state.resendQuotaUntil = Date.now() + 86400000;
    sessionStorage.setItem(key, JSON.stringify(state));
  });
  const resend = page.getByRole('button', { name: '確認メール再送' });
  await resend.click();
  await expect(page.getByRole('alert')).toHaveText(
    '確認メールの送信が混み合っています。時間をおいて再送してください',
  );
  await expect(resend).toBeEnabled();
});
