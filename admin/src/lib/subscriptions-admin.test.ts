import { describe, expect, it } from 'vitest';
import {
  canStop,
  contractSummary,
  planProblems,
  type AdminSubscription,
  type PlanFields,
} from './subscriptions-admin';

const plan = (over: Partial<PlanFields> = {}): PlanFields => ({
  period: 'month',
  trial_days: 3,
  plan_group: 'utamita.pro',
  features: [{ app_id: 'a', feature: 'pro' }],
  ...over,
});
const contract = (over: Partial<AdminSubscription> = {}): AdminSubscription => ({
  id: 's',
  user_id: 'u',
  product_name: 'プロ',
  app_name: 'うたみたA',
  period: 'month',
  amount_jpy: 500,
  status: 'active',
  in_trial: false,
  renew: true,
  period_end: '2027-02-01',
  grace_until: null,
  stop_reason: null,
  remote_id: null,
  remote_pending: false,
  paid_jpy: 0,
  created_at: '',
  ended_at: null,
  ...over,
});

describe('29 §9 サブスクの管理', () => {
  it('プランの入力の足りないところを言う', () => {
    expect(planProblems(plan())).toEqual([]);
    expect(planProblems(plan({ period: null }))).toHaveLength(1);
    expect(planProblems(plan({ plan_group: 'プロ' }))).toHaveLength(1);
    expect(planProblems(plan({ trial_days: 61 }))).toHaveLength(1);
    expect(planProblems(plan({ trial_days: 1.5 }))).toHaveLength(1);
    expect(planProblems(plan({ features: [] }))).toHaveLength(1);
    expect(planProblems(plan({ features: [{ app_id: '', feature: 'pro' }] }))).toHaveLength(1);
    expect(planProblems(plan({ features: [...plan().features, ...plan().features] }))).toEqual([
      '同じ機能が 2 回入っています',
    ]);
  });
  it('契約の状態を 1 行で読める', () => {
    expect(contractSummary(contract())).toBe('有効　次の引き落とし 2027-02-01');
    expect(contractSummary(contract({ in_trial: true }))).toContain('お試し中');
    expect(contractSummary(contract({ renew: false, stop_reason: 'user' }))).toBe(
      '更新停止（本人が解約）　2027-02-01 に終了',
    );
    expect(contractSummary(contract({ status: 'past_due', grace_until: '2027-02-08' }))).toContain(
      '2027-02-08',
    );
    expect(contractSummary(contract({ status: 'ended', stop_reason: 'payment' }))).toBe(
      '終了（払い直しなし）',
    );
  });
  it('理由が無い・もう止まっている契約は止められない', () => {
    expect(canStop(contract(), '本人の依頼')).toBe(true);
    expect(canStop(contract(), ' ')).toBe(false);
    expect(canStop(contract({ renew: false }), '理由')).toBe(false);
    expect(canStop(contract({ status: 'ended' }), '理由')).toBe(false);
  });
});
