// 29 §9 の管理画面（A25 サブスク・A03 のプラン）の型と判定。

export const contractLabels: Record<string, string> = {
  starting: '申し込み中',
  active: '有効',
  past_due: '引き落とし失敗（払い直し待ち）',
  ended: '終了',
  failed: '申し込み不成立',
};
export const stopReasons: Record<string, string> = {
  user: '本人が解約',
  payment: '払い直しなし',
  refund: '返金',
  chargeback: 'チャージバック',
  account: '退会・停止',
  app: 'アプリの公開終了',
  admin: '運営が停止',
};
export const periodLabels: Record<string, string> = { month: '月額', year: '年額' };

export interface PlanFeature {
  app_id: string;
  feature: string;
}
export interface PlanFields {
  period: 'month' | 'year' | null;
  trial_days: number;
  plan_group: string | null;
  features: PlanFeature[];
}
export interface AdminSubscription {
  id: string;
  user_id: string;
  product_name: string;
  app_name: string;
  period: string;
  amount_jpy: number;
  status: string;
  in_trial: boolean;
  renew: boolean;
  period_end: string;
  grace_until: string | null;
  stop_reason: string | null;
  remote_id: string | null;
  remote_pending: boolean;
  paid_jpy: number;
  created_at: string;
  ended_at: string | null;
}

/** サーバーと同じ決まりで、足りないところを文で返す（空なら保存できる）。 */
export function planProblems(plan: PlanFields): string[] {
  const out: string[] = [];
  if (!plan.period) out.push('期間を選んでください');
  if (!/^[a-z0-9][a-z0-9._-]{2,60}$/.test(plan.plan_group ?? ''))
    out.push('プランの組は、英小文字・数字・._- で 3〜61 文字です');
  if (!Number.isInteger(plan.trial_days) || plan.trial_days < 0 || plan.trial_days > 60)
    out.push('お試しは 0〜60 日です');
  if (plan.features.length === 0) out.push('開く機能を 1 つ以上足してください');
  if (plan.features.some((f) => !f.app_id || !/^[a-z][a-z0-9_]{1,30}$/.test(f.feature)))
    out.push(
      '機能は、アプリを選び、英小文字で始まる 2〜31 文字（英小文字・数字・_）で書いてください',
    );
  const seen = new Set(plan.features.map((f) => f.app_id + ' ' + f.feature));
  if (seen.size !== plan.features.length) out.push('同じ機能が 2 回入っています');
  return out;
}

/** 契約の状態を 1 行で。 */
export function contractSummary(s: AdminSubscription): string {
  const label = contractLabels[s.status] ?? s.status;
  if (s.status === 'past_due') return label + '　期限 ' + (s.grace_until ?? '');
  if (s.status === 'active' && !s.renew)
    return (
      '更新停止（' + (stopReasons[s.stop_reason ?? ''] ?? '—') + '）　' + s.period_end + ' に終了'
    );
  if (s.status === 'active')
    return (s.in_trial ? 'お試し中' : label) + '　次の引き落とし ' + s.period_end;
  if (s.status === 'ended') return label + '（' + (stopReasons[s.stop_reason ?? ''] ?? '—') + '）';
  return label;
}

export function canStop(s: AdminSubscription, reason: string) {
  return (
    s.renew &&
    ['starting', 'active', 'past_due'].includes(s.status) &&
    reason.trim() !== '' &&
    Array.from(reason).length <= 500
  );
}
