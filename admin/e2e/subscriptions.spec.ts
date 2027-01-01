import { expect, test } from '@playwright/test';

test('A25 サブスク：販売をオンにし、契約を止める', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await page.getByRole('link', { name: 'サブスク', exact: true }).first().click();
  await expect(page.getByText('販売：オフ')).toBeVisible();
  await page.getByRole('button', { name: '販売を始める' }).click();
  await expect(page.getByText('販売：オン')).toBeVisible();
  await expect(page.getByText('次の引き落とし 2027-02-01')).toBeVisible();
  await page.getByRole('button', { name: 'この契約を止める' }).click();
  const stop = page.getByRole('button', { name: '止める（TOTP確認）' });
  await expect(stop).toBeDisabled();
  await page.getByLabel('理由（必須）').fill('本人の依頼');
  await stop.click();
  await expect(page.getByText('更新停止（運営が停止）')).toBeVisible();
});
