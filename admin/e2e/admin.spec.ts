import { test, expect } from '@playwright/test';
import type { Page } from '@playwright/test';

async function login(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
}
async function confirm(page: Page) {
  await page
    .getByRole('dialog', { name: '操作確認' })
    .getByRole('button', { name: '実行' })
    .click();
  const dialog = page.getByRole('dialog', { name: 'TOTP再入力' });
  await expect(dialog).toBeVisible();
  await dialog.getByLabel('TOTP').fill('123456');
  await dialog.getByRole('button', { name: '確認', exact: true }).click();
}
test('WP5-E01 ログイン（TOTP）', async ({ page }) => {
  await page.goto('/admin/login');
  await page.getByLabel('メール', { exact: true }).fill('mock@example.test');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('999999');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('TOTPが不正');
  await page.getByLabel('パスワード', { exact: true }).fill('fixture-only-pass');
  await page.getByLabel('TOTP', { exact: true }).fill('123456');
  await page.getByRole('button', { name: 'ログイン', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'ダッシュボード' })).toBeVisible();
});
test('WP5-E02 承認→停止→戻す', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.getByRole('link', { name: 'リリース管理' }).first().click();
  await page.getByLabel('対象リリース').selectOption({ label: '2.0.0 / android / testing' });
  await page.getByRole('button', { name: '本番承認', exact: true }).click();
  await confirm(page);
  await expect(page.getByText('状態：rolling')).toBeVisible();
  await expect(page.getByText('段階：5%')).toBeVisible();
  await page.getByRole('button', { name: '停止', exact: true }).click();
  await page
    .getByRole('dialog', { name: '操作確認' })
    .getByRole('button', { name: '実行' })
    .click();
  await expect(page.getByText('状態：halted')).toBeVisible();
  await page.getByRole('button', { name: '戻す', exact: true }).click();
  await page
    .getByRole('dialog', { name: '操作確認' })
    .getByRole('button', { name: '実行' })
    .click();
  await expect(page.getByText('旧版の再取込を開始しました')).toBeVisible();
  await page.getByLabel('対象リリース').selectOption({ label: '1.0.0 / android / superseded' });
  const approve = page.getByRole('button', { name: '本番承認', exact: true });
  await expect(approve).toBeVisible({ timeout: 10000 });
  await approve.click();
  await page
    .getByRole('dialog', { name: '操作確認' })
    .getByRole('button', { name: '実行' })
    .click();
  await expect(page.getByText('状態：live')).toBeVisible();
  await expect(page.getByText('段階：100%')).toBeVisible();
});
test('WP5-E03 チケット返信', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: '問い合わせ', exact: true }).click();
  await page.getByRole('link', { name: '起動しない' }).click();
  await page.getByLabel('返信本文').fill('再起動してください');
  await page.getByRole('button', { name: '返信', exact: true }).click();
  await expect(page.getByText('再起動してください', { exact: true })).toBeVisible();
});
test('WP5-E04 一時制限の解除', async ({ page }) => {
  await login(page);
  await page.getByRole('link', { name: 'セキュリティ', exact: true }).click();
  await page.getByLabel('対応メモ').fill('誤検知の確認済み');
  await page.getByRole('button', { name: '一時制限解除' }).click();
  await expect(page.getByText('対応済み：誤検知の確認済み')).toBeVisible();
  await page.getByRole('link', { name: 'アカウント', exact: true }).click();
  await page.getByRole('link', { name: '模擬利用者' }).click();
  await expect(page.getByText(/ダウンロード制限：なし/)).toBeVisible();
});

test('WP5-X09 360pxでFAQと既知不具合を行編集', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page);
  await page.getByRole('link', { name: '問い合わせ', exact: true }).click();
  const faq = page.locator('section').filter({
    has: page.getByRole('heading', { name: 'FAQ管理', exact: true }),
  });
  const addFaq = faq.locator('form').filter({
    has: page.getByRole('heading', { name: 'FAQ追加', exact: true }),
  });
  await addFaq.getByLabel('Slug', { exact: true }).fill('mobile-faq');
  await addFaq.getByLabel('タイトル').fill('モバイルFAQ');
  await addFaq.getByLabel('本文').fill('試験用本文');
  await addFaq.getByLabel('並び順').fill('3');
  await addFaq.getByRole('button', { name: '保存', exact: true }).click();
  const editFaq = faq.locator('form').filter({
    has: page.getByRole('heading', { name: 'モバイルFAQ', exact: true }),
  });
  await editFaq.getByLabel('並び順').fill('1');
  await editFaq.getByRole('button', { name: '保存', exact: true }).click();
  await expect(editFaq.getByLabel('並び順')).toHaveValue('1');
  page.once('dialog', (dialog) => dialog.accept());
  await editFaq.getByRole('button', { name: '削除', exact: true }).click();
  await expect(editFaq).toHaveCount(0);

  const known = page.locator('section').filter({
    has: page.getByRole('heading', { name: '既知の不具合', exact: true }),
  });
  const addIssue = known.locator('form').filter({
    has: page.getByRole('heading', { name: '既知不具合追加', exact: true }),
  });
  await addIssue.getByLabel('キーワード（1行に1件）').fill('起動\n停止');
  await addIssue.getByLabel('返信文').fill('試験用返信');
  await addIssue.getByRole('button', { name: '保存', exact: true }).click();
  // 追加の保存と再読み込みが終わってから編集する（入力中に行が再生成されるのを避ける）
  await expect(addIssue.getByLabel('返信文')).toHaveValue('');
  const editIssue = known.locator('form').filter({
    has: page.getByRole('heading', { name: '起動 / 停止', exact: true }),
  });
  await editIssue.getByLabel('返信文').fill('編集後の返信');
  await editIssue.getByRole('button', { name: '保存', exact: true }).click();
  await expect(editIssue.getByLabel('返信文')).toHaveValue('編集後の返信');
  page.once('dialog', (dialog) => dialog.accept());
  await editIssue.getByRole('button', { name: '削除', exact: true }).click();
  await expect(editIssue).toHaveCount(0);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
});

test('WP5-X10 360pxで分類ルールの並び替えと検知ルールの全件保存', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page);
  await page.getByRole('link', { name: '問い合わせ', exact: true }).click();
  const rules = page.locator('section').filter({
    has: page.getByRole('heading', { name: '自動分類ルール', exact: true }),
  });
  await rules.getByRole('button', { name: '分類ルール追加' }).click();
  await rules
    .getByRole('group', { name: '分類ルール 1' })
    .getByLabel('キーワード（1行に1件）')
    .fill('起動');
  await rules.getByRole('button', { name: '分類ルール追加' }).click();
  await rules
    .getByRole('group', { name: '分類ルール 2' })
    .getByLabel('キーワード（1行に1件）')
    .fill('停止');
  await rules
    .getByRole('group', { name: '分類ルール 2' })
    .getByRole('button', { name: '上へ' })
    .click();
  page.once('dialog', (dialog) => dialog.accept());
  await rules.getByRole('button', { name: '全件保存' }).click();
  await expect(rules.getByRole('status')).toHaveText('保存しました');
  await expect(
    rules.getByRole('group', { name: '分類ルール 1' }).getByLabel('キーワード（1行に1件）'),
  ).toHaveValue('停止');
  await rules
    .getByRole('group', { name: '分類ルール 2' })
    .getByRole('button', { name: '削除' })
    .click();
  page.once('dialog', (dialog) => dialog.accept());
  await rules.getByRole('button', { name: '全件保存' }).click();
  await expect(rules.getByRole('status')).toHaveText('保存しました');
  await expect(rules.getByRole('group', { name: '分類ルール 2' })).toHaveCount(0);

  await page.getByRole('link', { name: 'セキュリティ', exact: true }).click();
  const guards = page.locator('section').filter({
    has: page.getByRole('heading', { name: '検知ルール', exact: true }),
  });
  await guards.getByRole('button', { name: '検知ルール追加' }).click();
  const second = guards.getByRole('group', { name: '検知ルール 2' });
  await second.getByLabel('種類', { exact: true }).fill('mock-event');
  await second.getByLabel('処置', { exact: true }).fill('download_suspend_24h');
  page.once('dialog', (dialog) => dialog.accept());
  await guards.getByRole('button', { name: '全件保存' }).click();
  await expect(guards.getByRole('status')).toHaveText('保存しました');
  const kinds = guards.getByLabel('種類', { exact: true });
  const values = () => kinds.evaluateAll((els) => els.map((el) => (el as HTMLInputElement).value));
  await expect.poll(values).toContain('mock-event');
  const index = (await values()).indexOf('mock-event');
  const count = (await values()).length;
  await guards
    .getByRole('group', { name: `検知ルール ${index + 1}` })
    .getByRole('button', { name: '削除' })
    .click();
  page.once('dialog', (dialog) => dialog.accept());
  await guards.getByRole('button', { name: '全件保存' }).click();
  await expect(guards.getByRole('status')).toHaveText('保存しました');
  await expect.poll(values).not.toContain('mock-event');
  await expect(kinds).toHaveCount(count - 1);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(360);
});
