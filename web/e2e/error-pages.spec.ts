import { test, expect } from '@playwright/test';

test('存在しないアプリは404画面と通常ナビを表示', async ({ page }) => {
  await page.goto('/apps/missing-app');
  await expect(page.getByRole('heading', { name: 'ページが見つかりません' })).toBeVisible();
  await expect(page.locator('.error-card')).toContainText('404');
  await expect(page.getByRole('navigation', { name: 'サイドナビゲーション' })).toBeVisible();
  await page.getByRole('link', { name: 'ホームへ戻る' }).click();
  await expect(page).toHaveURL(/\/$/);
});

test('APIの500は再読み込み可能な500画面を表示', async ({ page }) => {
  await page.addInitScript(() => {
    const original = window.fetch.bind(window);
    window.fetch = (input, init) => {
      const url = new URL(input instanceof Request ? input.url : String(input), location.href);
      if (url.pathname === '/v1/apps/error-fixture') {
        return Promise.resolve(
          new Response(
            JSON.stringify({
              error: { code: 'internal_error', message: 'fixture', retry_after: null },
            }),
            { status: 500, headers: { 'Content-Type': 'application/json' } },
          ),
        );
      }
      return original(input, init);
    };
  });
  await page.goto('/apps/error-fixture');
  await expect(page.getByRole('heading', { name: '問題が発生しました' })).toBeVisible();
  await expect(page.locator('.error-card')).toContainText('500');
  await expect(page.getByRole('button', { name: '再読み込み' })).toBeEnabled();
  await expect(page.getByRole('navigation', { name: 'サイドナビゲーション' })).toBeVisible();
});
