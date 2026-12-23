import { expect, test } from '@playwright/test';

test('WP15-E01 トップのタイトルは PenACE.oc', async ({ page }) => {
  await page.goto('/');
  await expect(page).toHaveTitle('PenACE.oc');
  await expect(
    page.getByRole('heading', { level: 1, name: 'PenACE.oc', exact: true }),
  ).toBeVisible();
  await expect(page.locator('header .brand')).toHaveText('PenACE.oc');
});
