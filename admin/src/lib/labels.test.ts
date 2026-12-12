import { expect, it } from 'vitest';
import { label } from './labels';
import { releaseActions } from './model';

it('WP13C-V01 設計表の全値', () => {
  const cases = {
    draft: '下書き',
    published: '公開',
    hidden: '非公開',
    imported: '取込済み',
    verified: '確認済み',
    rejected: '却下',
    testing: 'テスト配信中',
    rolling: '段階公開中',
    live: '公開中',
    halted: '停止中',
    superseded: '旧版',
    android: 'Android',
    windows: 'Windows',
    macos: 'Mac',
    ios: 'iPhone',
    active: '有効',
    delete_pending: '削除待ち',
    deleted: '削除済み',
    suspended: '停止中',
  };
  for (const [value, expected] of Object.entries(cases)) {
    expect(label(value)).toBe(expected);
  }
});

it('WP13C-V02 未知の値をそのまま表示', () => {
  expect(label('future_state')).toBe('future_state');
  expect(label('constructor')).toBe('constructor');
});

it('WP13C-V03 rollingだけ完了ボタンを表示', () => {
  for (const state of [
    'imported',
    'verified',
    'rejected',
    'testing',
    'live',
    'halted',
    'superseded',
  ]) {
    expect(releaseActions(['complete'], state)).toEqual([]);
  }
  expect(releaseActions(['complete'], 'rolling')).toEqual(['complete']);
  expect(releaseActions([], 'rolling')).toEqual([]);
});
