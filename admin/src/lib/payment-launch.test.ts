import { describe, expect, it } from 'vitest';
import { canSaveCheck, checksComplete, launchItems } from './payment-launch';

describe('課金開始確認', () => {
  it('3項目すべてが済むまで開始条件を満たさない', () => {
    const rows = launchItems.map((item) => ({
      item,
      checked: true,
      checked_at: null,
      checked_by: null,
      note: '確認済み',
    }));
    expect(checksComplete(rows)).toBe(true);
    expect(checksComplete(rows.slice(0, 2))).toBe(false);
    expect(checksComplete(rows.map((r, i) => ({ ...r, checked: i !== 1 })))).toBe(false);
  });

  it('メモなし・200文字超・課金中の解除は保存できない', () => {
    expect(canSaveCheck(' ', true, false)).toBe(false);
    expect(canSaveCheck('あ'.repeat(201), true, false)).toBe(false);
    expect(canSaveCheck('審査済み', false, true)).toBe(false);
    expect(canSaveCheck('審査済み', true, true)).toBe(true);
    expect(canSaveCheck('あ'.repeat(200), false, false)).toBe(true);
  });
});
