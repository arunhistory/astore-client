import { expect, it } from 'vitest';
import { label, playProtectWarningLabel, devRegistrationValues } from './labels';

it('WP14C-V01 警告の日本語表示', () => {
  expect(playProtectWarningLabel({ type: 'target_sdk_old', target_sdk: 34, recommended: 35 })).toBe(
    '対象の Android が古い（34。35 以上を推奨）',
  );
  expect(
    playProtectWarningLabel({
      type: 'sensitive_permission',
      permissions: [
        'android.permission.READ_SMS',
        'android.permission.BIND_ACCESSIBILITY_SERVICE',
        'future.permission',
      ],
    }),
  ).toBe(
    'Play プロテクトに止められやすい権限：SMS の読み取り、ユーザー補助サービス、future.permission',
  );
});
it('WP14C-V02 開発者登録の表示', () => {
  expect(devRegistrationValues.map(label)).toEqual(['未登録', '審査中', '登録済み']);
  expect(label('future_registration')).toBe('future_registration');
});
