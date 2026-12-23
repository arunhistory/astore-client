import { test, expect, type Page } from '@playwright/test';

// 20 §15.2 Web 6 件・22 §14.2 Web 2 件と、W21（パスキー）の入口。
async function login(page: Page, target: string) {
  await page.goto('/login?return_to=' + encodeURIComponent(target));
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
}

test('WP30W01 W03 はダウンロードのボタンが無く「アプリで開く」だけ', async ({ page }) => {
  await login(page, '/apps/kingdom30');
  await expect(page).toHaveURL(/\/apps\/kingdom30$/);
  const actions = page.locator('.download-actions');
  await expect(actions.getByRole('link', { name: 'Android アプリで開く' })).toHaveAttribute(
    'href',
    '/get-app?app=kingdom30',
  );
  await expect(actions.getByRole('link', { name: 'ランチャーで開く' })).toHaveAttribute(
    'href',
    'penaceoc://app/kingdom30',
  );
  await expect(page.getByRole('button', { name: /ダウンロード/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: '入手する' })).toHaveCount(0);
});

test('WP30W02 ランチャー未公開は「準備中」', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByText('Windows 版（PenACE.oc ランチャー）は準備中です')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Microsoft Store で入手' })).toHaveCount(0);
});

test('WP30W03 ランチャー公開後は Microsoft Store の URL', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('wp30-launcher', 'published'));
  await page.goto('/');
  await expect(page.getByRole('link', { name: 'Microsoft Store で入手' }).first()).toHaveAttribute(
    'href',
    'https://apps.microsoft.com/detail/9NPENACE0001',
  );
  await expect(page.getByText('Windows 版（PenACE.oc ランチャー）は準備中です')).toHaveCount(0);
});

test('WP30W04 /login でログインでき、/signup はアプリの案内だけ', async ({ page }) => {
  await page.goto('/signup');
  await expect(page).toHaveURL(/\/\?signup=app$/);
  await expect(page.getByRole('status')).toHaveText('アカウントはアプリで作れます。');
  await expect(page.getByRole('button', { name: '登録する' })).toHaveCount(0);
  await page.goto('/login');
  await expect(page.getByText('アカウントはアプリで作れます。')).toBeVisible();
  await login(page, '/me/lists');
  await expect(page).toHaveURL(/\/me\/lists$/);
  await expect(page.getByRole('button', { name: 'ログアウト', exact: true }).first()).toBeVisible();
});

test('WP30W05 W18 ランキングは見るだけで絞り込める', async ({ page }) => {
  await page.goto('/ranking');
  await expect(page.getByRole('heading', { name: 'ランキング' })).toBeVisible();
  const first = page.locator('main').getByRole('link').filter({ hasText: '30日王国' }).first();
  await expect(first).toBeVisible();
  const request = page.waitForRequest((r) => r.url().includes('/v1/ranking?'));
  await page.getByLabel('対応OS').selectOption('windows');
  await page.getByLabel('種類').selectOption('rating');
  await page.getByRole('button', { name: '再取得' }).click();
  const url = new URL((await request).url());
  expect(url.searchParams.get('kind')).toBe('rating');
  expect(url.searchParams.get('os')).toBe('windows');
  await expect(page.getByRole('button', { name: /入手|ダウンロード/ })).toHaveCount(0);
});

test('WP30W06 W07 の再設定のあとアプリでのログインを案内する', async ({ page }) => {
  await page.goto('/reset/confirm?token=mock-reset');
  await page.getByLabel('新しいパスワード').fill('fixture-reset-pass');
  await page.getByRole('button', { name: '送信' }).click();
  await expect(page.getByRole('status')).toContainText('再設定しました');
  await expect(
    page.getByText('PenACE.oc アプリ・ランチャーを開き、新しいパスワードでログインしてください。'),
  ).toBeVisible();
  await expect(page.getByRole('link', { name: 'アプリを入手' })).toHaveAttribute(
    'href',
    '/get-app',
  );
});

test('WP30W07 W13 /contact は入力欄が無く、アプリへの案内と FAQ だけ', async ({ page }) => {
  await page.goto('/contact');
  await expect(page.getByText(/アプリ・ランチャーのアカウント画面から/)).toBeVisible();
  await expect(page.getByRole('link', { name: 'よくある質問を見る' })).toHaveAttribute(
    'href',
    '/help',
  );
  await expect(page.locator('main input, main textarea, main select')).toHaveCount(0);
  await expect(page.getByRole('button', { name: /送信/ })).toHaveCount(0);
});

test('WP30W08 W21 は形の悪いリンクを断り、登録はアプリへ案内する', async ({ page }) => {
  await page.goto('/passkey?flow=login&ticket=x&port=80');
  await expect(page.getByRole('alert')).toContainText('リンクが正しくありません');
  await page.goto('/passkey?flow=register&ticket=00000000-0000-4000-8000-0000000000aa&port=50123');
  await expect(page.getByRole('status')).toContainText('アプリのアカウント画面から');
  await expect(page.getByRole('button', { name: 'パスキーを使う' })).toHaveCount(0);
});
