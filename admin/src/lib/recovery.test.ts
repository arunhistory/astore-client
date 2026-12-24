import { describe, expect, it } from 'vitest';
import { checkRows, recoveryStatusLabel } from './recovery';

describe('アカウント復旧の表示', () => {
  it('未登録・未入力は合否と分けて出す', () => {
    const rows = checkRows({
      birth_date: true,
      answer: null,
      signup_month: false,
      apps_given: 3,
      apps_matched: 2,
      device: null,
    });
    expect(rows.map((r) => r.value)).toEqual([
      '合っている',
      '未登録',
      '合っていない',
      '2 / 3 本が合っている',
      '入力なし',
    ]);
  });
  it('状態の名前', () => {
    expect(recoveryStatusLabel('pending')).toBe('待ち');
    expect(recoveryStatusLabel('')).toBe('すべて');
  });
});
