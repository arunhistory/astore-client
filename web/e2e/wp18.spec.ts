import { test, expect, type Page } from '@playwright/test';
async function login(page: Page, target = '/account') {
  await page.goto('/login?return_to=' + encodeURIComponent(target));
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
}
test('WP18W11 新端末は確認コード後にログイン', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('wp18-new-device', 'true'));
  await login(page);
  await page.getByLabel('確認コード').fill('12345');
  await expect(page.getByRole('button', { name: '確認する' })).toBeDisabled();
  await page.getByLabel('確認コード').fill('999999');
  await page.getByRole('button', { name: '確認する' }).click();
  await expect(page.getByRole('alert')).toContainText('残り4回');
  await page.getByLabel('確認コード').fill('123456');
  await page.getByRole('button', { name: '確認する' }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole('button', { name: 'ログアウト', exact: true }).first()).toBeVisible();
});
