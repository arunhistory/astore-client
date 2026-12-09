import { test, expect, type Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
}
async function releases(page: Page) {
  await login(page);
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.getByRole('link', { name: 'リリース管理' }).first().click();
}
async function importTag(page: Page, tag: string) {
  await page.getByLabel('タグ').selectOption(tag);
  const response = page.waitForResponse(
    (r) => r.url().endsWith('/releases/import') && r.request().method() === 'POST',
  );
  await page.getByRole('button', { name: '取込', exact: true }).click();
  const result = await response;
  expect(result.status()).toBe(202);
  expect((await result.json()).release_ids).toEqual([]);
}

test('ImportJob完了でリリース一覧更新', async ({ page }) => {
  await releases(page);
  await importTag(page, 'v3.0.0');
  await expect(page.getByRole('region', { name: '取込状況' })).toContainText('done', {
    timeout: 12000,
  });
  await expect(page.getByLabel('対象リリース').locator('option')).toContainText([
    '選択してください',
    '2.0.0 / Android / testing',
    '1.0.0 / Android / superseded',
    '3.0.0 / Android / verified',
  ]);
  await page.getByLabel('ファイル').setInputFiles({
    name: 'fixture.apk',
    mimeType: 'application/vnd.android.package-archive',
    buffer: Buffer.from('mock file'),
  });
  await page.getByLabel('版番号').fill('3.0.2');
  const uploaded = page.waitForResponse(
    (r) => r.url().endsWith('/releases/upload') && r.request().method() === 'POST',
  );
  await page.getByRole('button', { name: 'アップロード' }).click();
  expect((await uploaded).status()).toBe(202);
  await expect(page.getByLabel('対象リリース').locator('option').last()).toHaveText(
    '3.0.2 / Android / verified',
    { timeout: 12000 },
  );
});

test('ImportJob失敗を表示してリリースを追加しない', async ({ page }) => {
  await releases(page);
  await importTag(page, 'v3.0.1');
  await expect(page.getByRole('region', { name: '取込状況' })).toContainText('failed', {
    timeout: 12000,
  });
  await expect(page.getByRole('alert')).toContainText('Android APKが複数あります');
  await expect(page.getByLabel('対象リリース').locator('option')).toHaveCount(3);
});

test('失敗一覧を再取得する', async ({ page }) => {
  await releases(page);
  await importTag(page, 'v3.0.1');
  await expect(page.getByRole('region', { name: '失敗した取込' })).toContainText(
    'Android APKが複数あります',
    { timeout: 12000 },
  );
  await page.reload();
  await expect(page.getByRole('region', { name: '失敗した取込' })).toContainText('v3.0.1');
});

test('作成と編集のジャンルは固定10種', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  const genre = page.getByLabel('ジャンル');
  await expect(genre.locator('option:not([disabled])')).toHaveCount(10);
  await page.getByLabel('Slug').fill('genre-fixture');
  await page.getByLabel('アプリ名').fill('ジャンル試験');
  await genre.selectOption('tool');
  await page.getByRole('button', { name: '登録', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'アプリ編集：ジャンル試験' })).toBeVisible();
  await expect(page.getByLabel('ジャンル')).toHaveValue('tool');
  await expect(page.getByLabel('ジャンル').locator('option:not([disabled])')).toHaveCount(10);
});

test('メール送信指定は対象種類だけ', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'お知らせ', exact: true }).click();
  const email = page.getByLabel('メールでも送る');
  const kind = page.getByLabel('種類');
  for (const value of ['new', 'update', 'sale', 'important']) {
    await kind.selectOption(value);
    await expect(email).toBeEnabled();
  }
  await email.check();
  for (const value of ['incident', 'maintenance']) {
    await kind.selectOption(value);
    await expect(email).toBeDisabled();
    await expect(email).not.toBeChecked();
  }
  await kind.selectOption('important');
  await email.check();
  await page.getByLabel('タイトル').fill('試験通知');
  await page.getByLabel('本文').fill('試験用');
  await page.getByLabel('公開日時（UTC）').fill('2026-12-09T00:00');
  const request = page.waitForRequest(
    (r) => r.url().endsWith('/admin/v1/notices') && r.method() === 'POST',
  );
  await page.getByRole('button', { name: '保存', exact: true }).click();
  expect((await request).postDataJSON()).toMatchObject({ kind: 'important', send_email: true });
  await expect(page.getByRole('heading', { name: '試験通知' })).toBeVisible();
});
