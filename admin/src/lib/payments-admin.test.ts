import { describe, expect, it } from 'vitest';
import {
  canRefund,
  describeDiff,
  priceChangeNeedsTotp,
  reconcileSummary,
  refundBody,
  walletAdjustValid,
  yen,
  type RefundForm,
} from './payments-admin';

const paid = { status: 'paid', amount_jpy: 1200 };
const form = (over: Partial<RefundForm> = {}): RefundForm => ({
  reason: 'double_charge',
  note: '二重に引き落とされた',
  revoke: true,
  manual: false,
  manualAmount: 0,
  manualDate: '',
  ...over,
});

// 24 §16.2 管理画面（Vitest）3 件。
describe('24 §16.2 管理画面', () => {
  it('返金の理由とメモが無いと押せない', () => {
    expect(canRefund(form(), paid)).toBe(true);
    expect(canRefund(form({ reason: '' }), paid)).toBe(false);
    expect(canRefund(form({ note: '  ' }), paid)).toBe(false);
    expect(canRefund(form({ revoke: null }), paid)).toBe(false);
    expect(canRefund(form(), { status: 'refunded', amount_jpy: 1200 })).toBe(false);
    expect(
      canRefund(form({ manual: true, manualAmount: 1300, manualDate: '2026-12-24' }), paid),
    ).toBe(false);
    expect(canRefund(form({ manual: true, manualAmount: 1200, manualDate: '' }), paid)).toBe(false);
    expect(
      canRefund(form({ manual: true, manualAmount: 1200, manualDate: '2026-12-24' }), paid),
    ).toBe(true);
    expect(
      refundBody(form({ manual: true, manualAmount: 1200, manualDate: '2026-12-24' })),
    ).toEqual({
      reason: 'double_charge',
      note: '二重に引き落とされた',
      revoke: true,
      manual: { amount_jpy: 1200, date: '2026-12-24' },
    });
  });
  it('商品の価格の変更で TOTP の画面', () => {
    expect(priceChangeNeedsTotp(500, 800)).toBe(true);
    expect(priceChangeNeedsTotp(500, 500)).toBe(false);
    expect(priceChangeNeedsTotp(null, 800)).toBe(false);
  });
  it('突き合わせの差の表示', () => {
    expect(
      describeDiff({ fincode_order_id: 'pn1', ours: 'paid 1200', theirs: 'CAPTURED 1100' }),
    ).toBe('pn1：こちら 支払い済み ¥1,200 ／ fincode CAPTURED ¥1,100');
    expect(describeDiff({ fincode_order_id: 'pn2', ours: 'none', theirs: 'CAPTURED 100' })).toBe(
      'pn2：こちら 記録なし ／ fincode CAPTURED ¥100',
    );
    expect(reconcileSummary({ day: '2026-12-22', checked_at: '', diffs: [] })).toBe(
      '2026-12-22：差なし',
    );
  });
});

describe('A16 ウォレット', () => {
  it('0 は不可・理由が要る・残りより多くは引けない', () => {
    expect(walletAdjustValid(0, '理由', 10)).toBe(false);
    expect(walletAdjustValid(5, '', 10)).toBe(false);
    expect(walletAdjustValid(-11, 'お詫びの取り消し', 10)).toBe(false);
    expect(walletAdjustValid(-10, 'お詫びの取り消し', 10)).toBe(true);
    expect(yen(1234567)).toBe('¥1,234,567');
  });
});
