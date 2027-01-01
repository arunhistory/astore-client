import { test, expect } from '@playwright/test';
test('初回パスワードは自分のパスワードに変えるまでログインにならない', async ({ page }) => {
  await page.goto('/login?return_to=/account');
  await page.getByLabel('メール', { exact: true }).fill('initial@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('mock-pass-0001');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: '自分のパスワードを決める' })).toBeVisible();
  const submit = page.getByRole('button', { name: '決めてログイン' });
  const next = page.getByLabel('新しいパスワード', { exact: true });
  const again = page.getByLabel('新しいパスワード（確認）');
  await next.fill('short');
  await expect(submit).toBeDisabled();
  await next.fill('mock-pass-0001');
  await again.fill('mock-pass-0001');
  await submit.click();
  await expect(page.getByRole('alert')).toContainText('別のパスワード');
  await next.fill('my-own-password');
  await again.fill('my-own-password');
  const sent = page.waitForRequest('**/v1/auth/login/initial-password');
  await submit.click();
  expect((await sent).postDataJSON()).toEqual({
    challenge_id: expect.any(String),
    new_password: 'my-own-password',
  });
  await expect(page.getByRole('button', { name: 'ログアウト', exact: true }).first()).toBeVisible();
});
