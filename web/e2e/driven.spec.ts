import { expect, test } from '@playwright/test';

test('WP4G-E01 W01 区画表示', async ({ page }) => {
  await page.goto('/');
  await expect(page.locator('main section[data-kind] h2')).toHaveText([
    '今日の特集',
    'ある〜んのおすすめ',
    '新着',
    '人気ランキング',
    'お知らせ',
  ]);
});
