// 24 §9・§11 の管理画面（A23 注文・A24 売上・A16 ウォレット）の型と判定。

export const orderStatusLabels: Record<string, string> = {
  pending: '支払い待ち',
  awaiting_payment: '入金待ち',
  paid: '支払い済み',
  expired: '期限切れ',
  failed: '失敗',
  canceled: '取り消し',
  refunded: '返金済み',
  charged_back: 'チャージバック',
};
export const payTypeLabels: Record<string, string> = {
  Card: 'カード',
  Konbini: 'コンビニ',
  Paypay: 'PayPay',
  Virtualaccount: '銀行振込',
  Amazonpay: 'Amazon Pay',
  Applepay: 'Apple Pay',
  Googlepay: 'Google Pay',
};
export const refundReasons = [
  { id: 'double_charge', label: '二重請求・誤請求' },
  { id: 'wrong_charge', label: '金額の誤り' },
  { id: 'unusable_by_us', label: '運営の原因で使えない' },
  { id: 'discontinued', label: '販売をやめて使えない' },
  { id: 'minor_unauthorized', label: '未成年の無断購入' },
  { id: 'other_serious', label: 'その他の運営の重大な過失' },
] as const;

export interface AdminOrder {
  id: string;
  user_id: string;
  product_id: string;
  product_name: string;
  app_name: string;
  amount_jpy: number;
  status: string;
  pay_type: string | null;
  pay_with: string;
  review: boolean;
  fincode_order_id: string;
  created_at: string;
  paid_at: string | null;
  refunded_at: string | null;
  refund_reason: string | null;
  refund_note: string | null;
  revoke_on_refund: boolean | null;
  manual_refund_jpy: number | null;
  manual_refunded_on: string | null;
  pay_due_at: string | null;
}
export interface RefundForm {
  reason: string;
  note: string;
  revoke: boolean | null;
  manual: boolean;
  manualAmount: number;
  manualDate: string;
}
/** 返金は理由・メモ・権利を止めるかの選択が要る。手で返したなら金額（注文の額まで）と日付も（24 §9）。 */
export function canRefund(form: RefundForm, order: Pick<AdminOrder, 'status' | 'amount_jpy'>) {
  if (order.status !== 'paid') return false;
  if (!refundReasons.some((r) => r.id === form.reason)) return false;
  if (form.note.trim() === '' || form.revoke === null) return false;
  if (form.manual) {
    return (
      Number.isInteger(form.manualAmount) &&
      form.manualAmount >= 1 &&
      form.manualAmount <= order.amount_jpy &&
      /^\d{4}-\d{2}-\d{2}$/.test(form.manualDate)
    );
  }
  return true;
}
export function refundBody(form: RefundForm) {
  return {
    reason: form.reason,
    note: form.note.trim(),
    revoke: form.revoke,
    ...(form.manual ? { manual: { amount_jpy: form.manualAmount, date: form.manualDate } } : {}),
  };
}

export function yen(n: number) {
  return '¥' + n.toLocaleString('ja-JP');
}

export interface SalesRow {
  period: string;
  count: number;
  gross_jpy: number;
  refunded_jpy: number;
  by_method: Record<string, number>;
}
export interface ReconcileDiff {
  fincode_order_id: string;
  ours: string;
  theirs: string;
}
export interface Reconciliation {
  day: string;
  checked_at: string;
  diffs: ReconcileDiff[];
}
/** 突き合わせの差を 1 行の文にする（「none」は「無い」と読む）。 */
export function describeDiff(d: ReconcileDiff) {
  const side = (v: string) => {
    if (v === 'none') return '記録なし';
    const [status, amount] = v.split(' ');
    const label = orderStatusLabels[status] ?? status;
    return amount ? label + ' ' + yen(Number(amount)) : label;
  };
  return d.fincode_order_id + '：こちら ' + side(d.ours) + ' ／ fincode ' + side(d.theirs);
}
export function reconcileSummary(r: Reconciliation) {
  return r.diffs.length === 0 ? r.day + '：差なし' : r.day + '：差 ' + r.diffs.length + ' 件';
}

/** 価格の変更は TOTP の確認が要る（24 §2）。新しく作るときは要らない。 */
export function priceChangeNeedsTotp(before: number | null, after: number) {
  return before !== null && before !== after;
}

export interface Wallet {
  app_id: string;
  app_name: string;
  currency: string;
  balance: number;
  debt: number;
}
export function walletAdjustValid(delta: number, reason: string, balance: number) {
  return Number.isInteger(delta) && delta !== 0 && reason.trim() !== '' && balance + delta >= 0;
}
