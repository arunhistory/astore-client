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
  // ログイン直後はTOTPの有効期間内なので、再入力は不要。
  await expect(page.getByRole('dialog', { name: 'TOTP再入力' })).toHaveCount(0);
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
  await page.getByLabel('対象リリース').selectOption({ label: '2.0.0 / Android / testing' });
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
  await page.getByLabel('対象リリース').selectOption({ label: '1.0.0 / Android / superseded' });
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
  // 模擬事象が複数あるため、一時制限の対象になっている元の行だけを操作する。
  await page
    .getByRole('button', { name: '一時制限解除' })
    .filter({ visible: true })
    .and(page.locator('button:enabled'))
    .click();
  // 画面幅で片方だけ表示する一覧（スマホ用カードとPC用表）が両方DOMにあるため、見えている方だけを数える
  await expect(page.getByText('対応済み：誤検知の確認済み').filter({ visible: true })).toHaveCount(
    1,
  );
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
  await expect(editFaq.getByRole('button', { name: '削除', exact: true })).toBeEnabled();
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
  // 追加成功により追加フォームだけが初期化されたことを確認する。
  await expect(addIssue.getByLabel('返信文')).toHaveValue('');
  const editIssue = known.locator('form').filter({
    has: page.getByRole('heading', { name: '起動 / 停止', exact: true }),
  });
  await editIssue.getByLabel('返信文').fill('編集後の返信');
  await editIssue.getByRole('button', { name: '保存', exact: true }).click();
  await expect(editIssue.getByRole('button', { name: '削除', exact: true })).toBeEnabled();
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

// MSWを通る実際のPATCHを、ブラウザ側で解放されるまで止める。
// 固定時間のsleepではなく、通信開始と入力完了を同期させる。
async function holdNextPatch(page: Page, prefix: string) {
  await page.evaluate((target) => {
    const original = window.fetch;
    window.fetch = async (input, init) => {
      const url = new URL(input instanceof Request ? input.url : String(input), location.href);
      const method = init?.method ?? (input instanceof Request ? input.method : 'GET');
      if (method === 'PATCH' && url.pathname.startsWith(target)) {
        window.fetch = original;
        document.documentElement.dataset.wp5SavePending = 'true';
        await new Promise<void>((resolve) => {
          window.addEventListener('wp5-x11-release', () => resolve(), { once: true });
        });
        delete document.documentElement.dataset.wp5SavePending;
      }
      return original.call(window, input, init);
    };
  }, prefix);
}

async function releasePatch(page: Page) {
  await page.evaluate(() => window.dispatchEvent(new Event('wp5-x11-release')));
}

test('WP5-X11 別行の保存中・一覧再取得後も未保存の入力が残る', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page);
  await page.getByRole('link', { name: '問い合わせ', exact: true }).click();
  const faq = page.locator('section').filter({
    has: page.getByRole('heading', { name: 'FAQ管理', exact: true }),
  });
  const addFaq = faq.locator('form').filter({
    has: page.getByRole('heading', { name: 'FAQ追加', exact: true }),
  });
  for (const [slug, title] of [
    ['faq-a', 'FAQ A'],
    ['faq-b', 'FAQ B'],
  ]) {
    await addFaq.getByLabel('Slug', { exact: true }).fill(slug);
    await addFaq.getByLabel('タイトル').fill(title);
    await addFaq.getByLabel('本文').fill('初期本文');
    await addFaq.getByRole('button', { name: '保存', exact: true }).click();
    await expect(addFaq.getByLabel('Slug', { exact: true })).toHaveValue('');
  }
  const faqA = faq.locator('form').filter({
    has: page.getByRole('heading', { name: 'FAQ A', exact: true }),
  });
  const faqB = faq.locator('form').filter({
    has: page.getByRole('heading', { name: 'FAQ B', exact: true }),
  });
  await faqB.getByLabel('タイトル').fill('Bの未保存タイトル');
  await addFaq.getByLabel('Slug', { exact: true }).fill('faq-unsaved');
  await faqA.getByLabel('並び順').fill('5');
  await holdNextPatch(page, '/admin/v1/faqs/faq-a');
  await faqA.getByRole('button', { name: '保存', exact: true }).click();
  try {
    await expect(page.locator('html')).toHaveAttribute('data-wp5-save-pending', 'true');
    await expect(faqB.getByLabel('本文')).toBeEditable();
    await faqB.getByLabel('本文').fill('A保存中に入力した本文');
    await addFaq.getByLabel('本文').fill('追加フォームの未保存本文');
    await expect(faqB.getByRole('button', { name: '保存', exact: true })).toBeDisabled();
  } finally {
    await releasePatch(page);
  }
  await expect(faqA.getByRole('button', { name: '削除', exact: true })).toBeEnabled();
  await expect(faqA.getByLabel('並び順')).toHaveValue('5');
  await expect(faqB.getByLabel('タイトル')).toHaveValue('Bの未保存タイトル');
  await expect(faqB.getByLabel('本文')).toHaveValue('A保存中に入力した本文');
  await expect(addFaq.getByLabel('Slug', { exact: true })).toHaveValue('faq-unsaved');
  await expect(addFaq.getByLabel('本文')).toHaveValue('追加フォームの未保存本文');
  await faq.getByRole('button', { name: 'FAQ一覧取得' }).click();
  await expect(faq.getByRole('button', { name: 'FAQ一覧取得' })).toBeEnabled();
  await expect(faqA.getByLabel('並び順')).toHaveValue('5');
  await expect(faqB.getByLabel('本文')).toHaveValue('A保存中に入力した本文');
  await expect(addFaq.getByLabel('Slug', { exact: true })).toHaveValue('faq-unsaved');
  await faqB.getByRole('button', { name: '保存', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Bの未保存タイトル', exact: true })).toBeVisible();

  const known = page.locator('section').filter({
    has: page.getByRole('heading', { name: '既知の不具合', exact: true }),
  });
  const addIssue = known.locator('form').filter({
    has: page.getByRole('heading', { name: '既知不具合追加', exact: true }),
  });
  for (const word of ['不具合A', '不具合B']) {
    await addIssue.getByLabel('キーワード（1行に1件）').fill(word);
    await addIssue.getByLabel('返信文').fill('初期返信');
    await addIssue.getByRole('button', { name: '保存', exact: true }).click();
    await expect(addIssue.getByLabel('返信文')).toHaveValue('');
  }
  const issueA = known.locator('form').filter({
    has: page.getByRole('heading', { name: '不具合A', exact: true }),
  });
  const issueB = known.locator('form').filter({
    has: page.getByRole('heading', { name: '不具合B', exact: true }),
  });
  await issueB.getByLabel('返信文').fill('Bの未保存返信');
  await issueA.getByLabel('返信文').fill('Aの保存する返信');
  await holdNextPatch(page, '/admin/v1/known-issues/');
  await issueA.getByRole('button', { name: '保存', exact: true }).click();
  try {
    await expect(page.locator('html')).toHaveAttribute('data-wp5-save-pending', 'true');
    await expect(issueB.getByLabel('返信文')).toBeEditable();
    await issueB.getByLabel('返信文').fill('A保存中に入力した返信');
    await addIssue.getByLabel('返信文').fill('追加の未保存返信');
  } finally {
    await releasePatch(page);
  }
  await expect(issueA.getByRole('button', { name: '削除', exact: true })).toBeEnabled();
  await expect(issueB.getByLabel('返信文')).toHaveValue('A保存中に入力した返信');
  await expect(addIssue.getByLabel('返信文')).toHaveValue('追加の未保存返信');
  await known.getByRole('button', { name: '既知不具合一覧取得' }).click();
  await expect(known.getByRole('button', { name: '既知不具合一覧取得' })).toBeEnabled();
  await expect(issueA.getByLabel('返信文')).toHaveValue('Aの保存する返信');
  await expect(issueB.getByLabel('返信文')).toHaveValue('A保存中に入力した返信');
  await expect(addIssue.getByLabel('返信文')).toHaveValue('追加の未保存返信');
});

test('WP5D-E01 360pxで操作バー固定と許可操作のみ', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 800 });
  await login(page);
  await page.getByRole('link', { name: 'アプリ', exact: true }).click();
  await page.getByRole('link', { name: 'リリース管理' }).first().click();
  await page.getByLabel('対象リリース').selectOption({ label: '2.0.0 / Android / testing' });
  const bar = page.locator('.action-bar');
  await expect(bar).toBeVisible();
  await expect(bar).toHaveCSS('position', 'fixed');
  await expect(bar).toHaveCSS('bottom', '0px');
  await expect(bar.getByRole('button', { name: '本番承認' })).toBeVisible();
  await expect(bar.getByRole('button', { name: '停止', exact: true })).toHaveCount(0);
  await expect(bar.getByRole('button', { name: '一時停止', exact: true })).toHaveCount(0);
  await expect(bar.getByRole('button', { name: '再開', exact: true })).toHaveCount(0);
  await expect(bar.getByRole('button', { name: 'テスト配信開始' })).toHaveCount(0);
});
test('WP5D-E02 1280pxでサイドナビ', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await login(page);
  await expect(page.getByRole('navigation', { name: 'サイドナビゲーション' })).toBeVisible();
  await expect(page.locator('.admin-mobile-nav')).toBeHidden();
});
