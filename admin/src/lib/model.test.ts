import { describe, it, expect } from 'vitest';
import {
  releaseActions,
  validTotp,
  validReason,
  ticketQuery,
  securityQuery,
  auditQuery,
  rolloutLabel,
  needsTotpAgain,
} from './model';
import type { ReleaseAction } from './types';

const cases: [string, ReleaseAction[]][] = [
  ['WP5-U01 imported', []],
  ['WP5-U02 verified', ['start_testing', 'approve']],
  ['WP5-U03 rejected', []],
  ['WP5-U04 testing', ['approve']],
  ['WP5-U05 rolling', ['pause', 'halt']],
  ['WP5-U06 live', ['halt']],
  ['WP5-U07 halted', []],
  ['WP5-U08 superseded', []],
];
describe('サーバーのactionsに従う', () => {
  for (const [name, actions] of cases) {
    it(name, () => expect(releaseActions(actions)).toEqual(actions));
  }
});
it('WP5-U09 TOTP未入力', () => expect(validTotp('')).toBe(false));
it('WP5-U10 TOTP桁数不正', () => {
  for (const value of ['12345', '1234567', 'abcdef', '１２３４５６']) {
    expect(validTotp(value)).toBe(false);
  }
});
it('WP5-U11 TOTP正しい形式', () => expect(validTotp('123456')).toBe(true));
it('WP5-U12 API403で再表示', () => {
  expect(needsTotpAgain(403, 'totp_required')).toBe(true);
  expect(needsTotpAgain(403, 'csrf')).toBe(false);
});
it('WP5-U13 権利付与の理由空欄', () => expect(validReason('')).toBe(false));
it('WP5-U14 権利停止の理由空欄', () => expect(validReason('  ')).toBe(false));
it('WP5-U15 チケット絞り込み', () =>
  expect(ticketQuery('open', 'bug')).toBe('status=open&category=bug'));
it('WP5-U16 セキュリティ絞り込み', () => expect(securityQuery('high')).toBe('severity=high'));
it('WP5-U17 監査絞り込み', () =>
  expect(auditQuery({ actor_type: 'admin', action: 'approve', from: '', to: '' })).toBe(
    'actor_type=admin&action=approve',
  ));
it('WP5-U18 5%と次回時刻', () =>
  expect(rolloutLabel(5, '2026-01-01T00:00:00Z')).toEqual({
    progress: '5%',
    next: '2026-01-01T00:00:00Z',
  }));
it('WP5-U19 20%と次回時刻', () =>
  expect(rolloutLabel(20, '2026-01-01T00:00:00Z')).toEqual({
    progress: '20%',
    next: '2026-01-01T00:00:00Z',
  }));
it('WP5-U20 100%表示', () =>
  expect(rolloutLabel(100, null)).toEqual({ progress: '100%', next: '完了' }));
