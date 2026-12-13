import { test, expect, type Page } from '@playwright/test';
async function profile(page: Page) {
  await page.getByLabel('生年').selectOption('1990');
  await page.getByLabel('生月').selectOption('01');
  await page.getByLabel('生日').selectOption('01');
  await page.getByLabel('性別', { exact: true }).selectOption('none');
}
async function login(page: Page, target = '/account') {
  await page.goto('/login?return_to=' + encodeURIComponent(target));
  await page.getByLabel('メール', { exact: true }).fill('library@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
}
test('WP18W09 新規登録からメール確認', async ({ page }) => {
  await page.goto('/signup');
  await page.getByLabel('メール', { exact: true }).fill('profile@example.test');
  await page.getByLabel('表示名').fill('模擬登録');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-new-pass');
  await profile(page);
  await page.getByLabel('利用規約に同意', { exact: true }).check();
  await page.getByLabel('プライバシーポリシーに同意').check();
  await page.getByRole('button', { name: '登録する' }).click();
  await expect(page.getByText('確認メールを送信しました。', { exact: false })).toBeVisible();
  await page.goto('/verify?token=mock-verify');
  await expect(page.getByText('メール確認が完了しました')).toBeVisible();
  await page.goto('/account');
  await expect(page.getByText('生年月日：1990-01-01（変更不可）')).toBeVisible();
});
test('WP18W10 既存利用者のプロフィール入力', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('wp18-profile-required', 'true'));
  await login(page);
  await expect(page).toHaveURL(/\/account\/profile/);
  await profile(page);
  await page.getByRole('button', { name: '保存する' }).click();
  await expect(page).toHaveURL(/\/account$/);
  await expect(page.getByText('生年月日：1990-01-01（変更不可）')).toBeVisible();
});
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
  await expect(page).toHaveURL(/\/account$/);
});
test('WP18W12 性別変更', async ({ page }) => {
  await login(page);
  await expect(page).toHaveURL(/\/account$/);
  await page.getByLabel('性別', { exact: true }).selectOption('female');
  await page.getByRole('button', { name: '保存', exact: true }).click();
  await expect(page.getByText('保存しました', { exact: true })).toBeVisible();
  await page.reload();
  await expect(page.getByLabel('性別', { exact: true })).toHaveValue('female');
});
test('WP18W14 ホームの年代別棚', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem('wp18-shelf', 'true'));
  await page.goto('/');
  await expect(page.locator('[data-kind="age_popular"]')).toHaveCount(0);
  await login(page, '/');
  await expect(page.locator('[data-kind="age_popular"]')).toBeVisible();
  await expect(
    page
      .locator('[data-kind="age_popular"]')
      .getByRole('heading', { name: 'あなたと同じ年代で人気' }),
  ).toBeVisible();
});
