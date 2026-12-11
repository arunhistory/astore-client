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
  await expect(
    page.locator('section[data-kind="banner"] a').filter({ hasText: 'すべて見る' }),
  ).toHaveCount(0);
  await page
    .locator('section[data-kind="featured"]')
    .getByRole('link', { name: 'すべて見る' })
    .click();
  await expect(page).toHaveURL(/\/apps\?list=featured$/);
  await expect(page.getByRole('heading', { name: '特集', exact: true })).toBeVisible();
  await page.goto('/');
  await page
    .locator('section[data-kind="ranking"]')
    .getByRole('link', { name: 'すべて見る' })
    .click();
  await expect(page).toHaveURL(/\/apps\?list=apps&sort=popular$/);
});
