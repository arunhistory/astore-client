import { describe, expect, it } from 'vitest';
import {
  canHide,
  catalogStatus,
  editableGameFields,
  needsTotp,
  ngWordProblem,
  opsRecordValid,
  reviewQuery,
  reviewTabs,
  sectionPlatforms,
  validStoreUrl,
} from './wp30';

// 21 §20.2 管理画面（Vitest）6 件。
describe('21 §20.2 管理画面', () => {
  it('A17 の 3 タブの切り替え', () => {
    expect(reviewTabs.map((t) => t.label)).toEqual(['非公開', '要確認', 'すべて']);
    expect(reviewQuery('held')).toBe('/admin/v1/reviews?tab=held');
    expect(reviewQuery('review', 'a1')).toBe('/admin/v1/reviews?tab=review&app_id=a1');
    expect(reviewQuery('all', '', 'MjA')).toBe('/admin/v1/reviews?tab=all&cursor=MjA');
  });
  it('A17 の hide の理由が必須', () => {
    expect(canHide('', 'メモ')).toBe(false);
    expect(canHide('bogus', '')).toBe(false);
    expect(canHide('spam', '')).toBe(true);
    expect(canHide('other', ' ')).toBe(false);
    expect(canHide('other', '内容')).toBe(true);
  });
  it('A19 の key の欄は編集で触れない', () => {
    expect(editableGameFields('achievement', false)).toContain('key');
    expect(editableGameFields('achievement', true)).not.toContain('key');
    expect(editableGameFields('leaderboard', true)).not.toContain('key');
    expect(editableGameFields('leaderboard', true)).not.toContain('sort_order');
    expect(editableGameFields('leaderboard', true)).toContain('max_score');
  });
  it('A21 の「あと n 本」', () => {
    expect(catalogStatus(0)).toBe('あと 20 本');
    expect(catalogStatus(19)).toBe('あと 1 本');
    expect(catalogStatus(20)).toBe('申請できます');
    expect(validStoreUrl('https://apps.microsoft.com/detail/9ABC')).toBe(true);
    expect(validStoreUrl('https://example.com/x')).toBe(false);
  });
  it('A15 の platform に windows が選べる', () => {
    expect(sectionPlatforms.map((p) => p.id)).toEqual(['all', 'android', 'pc', 'windows']);
  });
  it('A22 の手入力の記録に TOTP の画面が出る', () => {
    expect(needsTotp('ops.record')).toBe(true);
    expect(needsTotp('review.publish')).toBe(false);
    expect(opsRecordValid('restore_drill', '練習した', true)).toBe(true);
    expect(opsRecordValid('restore_drill', '練習した', null)).toBe(false);
    expect(opsRecordValid('restore_drill', '', true)).toBe(false);
    expect(opsRecordValid('bogus', '内容', true)).toBe(false);
  });
});

describe('A18 NG ワード', () => {
  it('1〜40 文字・重複なし・500 語まで', () => {
    expect(ngWordProblem('', [])).not.toBe('');
    expect(ngWordProblem('あ'.repeat(41), [])).not.toBe('');
    expect(ngWordProblem('ばか', [{ word: 'ばか', severity: 'light' }])).toBe(
      'すでに登録されています',
    );
    const full = Array.from({ length: 500 }, (_, i) => ({
      word: 'w' + i,
      severity: 'light' as const,
    }));
    expect(ngWordProblem('新しい', full)).toBe('500 語まで登録できます');
    expect(ngWordProblem('ばか', [])).toBe('');
  });
});
