import { test, expect } from '@playwright/test';
test('WP18W13 傾向のセルから上位20件',async({page})=>{
  await page.goto('/admin/login');
  await page.getByLabel('メール',{exact:true}).fill('mock@example.test');
  await page.getByLabel('パスワード',{exact:true}).fill('fixture-only-pass');
  await page.getByLabel('TOTP',{exact:true}).fill('123456');
  await page.getByRole('button',{name:'ログイン',exact:true}).click();
  await expect(page.getByRole('heading',{name:'ダッシュボード'})).toBeVisible();
  await page.getByRole('link',{name:'傾向',exact:true}).click();
  const cell=page.getByRole('button',{name:'18〜24歳 男性 —',exact:true});
  await expect(cell).toBeVisible();
  const pending=page.waitForRequest(r=>r.url().includes('/stats/demographics/top?'));
  await cell.click();
  const query=new URL((await pending).url()).searchParams;
  expect(query.get('age_band')).toBe('18_24');
  expect(query.get('gender')).toBe('male');
  expect(query.get('limit')).toBe('20');
  await expect(page.getByRole('heading',{name:'人気アプリ 上位20件'})).toBeVisible();
});
