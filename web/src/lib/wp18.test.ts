import { it, expect } from 'vitest';
import { ApiError } from './api';
import {
  needsGuardian,
  profileValid,
  validCode,
  challengeMessage,
  profilePath,
  shelfItems,
} from './profile';
it('WP18W01 18歳未満のみ保護者同意', () => {
  expect(needsGuardian('2009-12-14', '2026-12-13')).toBe(true);
  expect(needsGuardian('2008-12-13', '2026-12-13')).toBe(false);
});
it('WP18W02 17歳の同意なしは送信不可', () => {
  const p = { birth_date: '2009-12-13', gender: 'none' as const, guardian_consent: false };
  expect(profileValid(p, '2026-12-13')).toBe(false);
  expect(profileValid({ ...p, guardian_consent: true }, '2026-12-13')).toBe(true);
});
it('WP18W03 使い捨てメールの文言', () => {
  expect(
    challengeMessage(
      new ApiError(400, { code: 'disposable_email', message: 'invalid', retry_after: null }),
      'invalid',
    ),
  ).toBe('このメールアドレスは使えません。普段お使いのアドレスで登録してください');
});
it('WP18W04 確認コードはASCII数字6桁', () => {
  for (const code of ['12345', '1234567', '１２３４５６', 'abcdef', '12345 '])
    expect(validCode(code)).toBe(false);
  expect(validCode('000001')).toBe(true);
});
it('WP18W05 残り回数', () => {
  expect(
    challengeMessage(
      new ApiError(400, {
        code: 'invalid_code',
        message: '違います',
        retry_after: null,
        remaining_attempts: 3,
      }),
      '違います',
    ),
  ).toBe('違います（残り3回）');
});
it('WP18W06 プロフィール必須はW17', () => {
  expect(profilePath({ profile_required: true }, '/library')).toBe(
    '/account/profile?return_to=%2Flibrary',
  );
  expect(profilePath({ profile_required: false }, '/library')).toBe('/library');
});
it('WP18W07 204では棚を表示しない', () => expect(shelfItems(undefined)).toEqual([]));
