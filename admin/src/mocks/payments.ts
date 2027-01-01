import { HttpResponse } from 'msw';
import { endpoint, invalid, missing } from './http';
import { launchItems, canSaveCheck, type LaunchCheck } from '../lib/payment-launch';
import type { AdminOrder, Wallet } from '../lib/payments-admin';
import type { AdminSubscription } from '../lib/subscriptions-admin';

const orders: AdminOrder[] = [
  {
    id: '11111111-1111-4111-8111-111111111111',
    user_id: 'u-demo',
    product_id: 'p-demo',
    product_name: '本編',
    app_name: '30日王国',
    amount_jpy: 1200,
    status: 'paid',
    pay_type: 'Card',
    pay_with: 'page',
    review: false,
    fincode_order_id: 'pn0123456789abcdef0123456789ab',
    created_at: new Date().toISOString(),
    paid_at: new Date().toISOString(),
    refunded_at: null,
    refund_reason: null,
    refund_note: null,
    revoke_on_refund: null,
    manual_refund_jpy: null,
    manual_refunded_on: null,
    pay_due_at: null,
  },
];
const subscriptions: AdminSubscription[] = [
  {
    id: '22222222-2222-4222-8222-222222222222',
    user_id: 'u-demo',
    product_name: 'プロ（月額）',
    app_name: '30日王国',
    period: 'month',
    amount_jpy: 500,
    status: 'active',
    in_trial: false,
    renew: true,
    period_end: '2027-02-01',
    grace_until: null,
    stop_reason: null,
    remote_id: 'ps0123456789abcdef0123456789ab',
    remote_pending: false,
    paid_jpy: 500,
    created_at: new Date().toISOString(),
    ended_at: null,
  },
];
const wallets: Wallet[] = [
  { app_id: 'demo', app_name: '30日王国', currency: 'coin', balance: 30, debt: 0 },
];

const initial: LaunchCheck[] = launchItems.map((item) => ({
  item,
  checked: false,
  checked_by: null,
  checked_at: null,
  note: '',
}));

function read(): LaunchCheck[] {
  try {
    return JSON.parse(sessionStorage.getItem('penace-launch-checks') ?? 'null') ?? initial;
  } catch {
    return initial;
  }
}

export const paymentHandlers = [
  endpoint('get', '/payments/orders', () => HttpResponse.json({ items: orders })),
  endpoint('get', '/payments/orders/:id', (_s, { params }) => {
    const order = orders.find((o) => o.id === params.id);
    if (!order) return missing();
    return HttpResponse.json({ order, entitlements: [], wallet_ledger: [] });
  }),
  endpoint('post', '/payments/orders/:id/refresh', () =>
    HttpResponse.json({ remote: { status: 'CAPTURED', amount_jpy: 1200, pay_type: 'Card' } }),
  ),
  endpoint(
    'post',
    '/payments/orders/:id/refund',
    async (_s, { params, request }) => {
      const order = orders.find((o) => o.id === params.id);
      if (!order) return missing();
      const b = (await request.json()) as { reason: string; note: string; revoke: boolean };
      if (!b.reason || !b.note || typeof b.revoke !== 'boolean') return invalid();
      Object.assign(order, {
        status: 'refunded',
        refund_reason: b.reason,
        refund_note: b.note,
        revoke_on_refund: b.revoke,
        refunded_at: new Date().toISOString(),
      });
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
  endpoint(
    'post',
    '/payments/orders/:id/chargeback',
    () => new HttpResponse(null, { status: 204 }),
    { dangerous: true },
  ),
  endpoint('get', '/products/paid', () => HttpResponse.json({ items: [] })),
  endpoint('get', '/payments/subscriptions', (_s, { request }) => {
    const status = new URL(request.url).searchParams.get('status');
    return HttpResponse.json({
      items: subscriptions.filter((s) => !status || s.status === status),
    });
  }),
  endpoint(
    'post',
    '/payments/subscriptions/:id/cancel',
    async (_s, { params, request }) => {
      const found = subscriptions.find((s) => s.id === params.id);
      if (!found) return missing();
      const b = (await request.json()) as { reason: string };
      if (!b.reason) return invalid();
      Object.assign(found, { renew: false, stop_reason: 'admin' });
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
  endpoint('get', '/payments/sales', () =>
    HttpResponse.json({
      items: [
        {
          period: '2026-12-23',
          count: 1,
          gross_jpy: 1200,
          refunded_jpy: 0,
          by_method: { Card: 1200 },
        },
      ],
    }),
  ),
  endpoint('get', '/payments/reconciliations', () =>
    HttpResponse.json({
      items: [
        {
          day: '2026-12-22',
          checked_at: new Date().toISOString(),
          diffs: [{ fincode_order_id: 'pnffff', ours: 'none', theirs: 'CAPTURED 100' }],
        },
      ],
    }),
  ),
  endpoint('get', '/users/:id/wallets', () => HttpResponse.json({ items: wallets })),
  endpoint(
    'post',
    '/users/:id/wallets',
    async (_s, { request }) => {
      const b = (await request.json()) as { app_id: string; currency: string; delta: number };
      const w = wallets.find((x) => x.app_id === b.app_id && x.currency === b.currency);
      if (!w) return invalid();
      w.balance += b.delta;
      return HttpResponse.json({ balance: w.balance });
    },
    { dangerous: true },
  ),
  endpoint('get', '/payments/launch-checks', () => HttpResponse.json({ items: read() })),
  endpoint(
    'put',
    '/payments/launch-checks/:item',
    async (state, { request, params }) => {
      const item = params.item;
      const rows = read();
      const old = rows.find((r) => r.item === item);
      if (!old) return missing();
      const body = (await request.json()) as { checked: boolean; note: string };
      if (
        typeof body.checked !== 'boolean' ||
        typeof body.note !== 'string' ||
        !canSaveCheck(body.note, body.checked, false)
      )
        return invalid();
      const next = rows.map((row) =>
        row.item === item
          ? {
              ...row,
              checked: body.checked,
              note: body.note,
              checked_at: new Date().toISOString(),
              checked_by: state.session.admin?.id ?? null,
            }
          : row,
      );
      sessionStorage.setItem('penace-launch-checks', JSON.stringify(next));
      return HttpResponse.json({ items: next });
    },
    { dangerous: true },
  ),
];
