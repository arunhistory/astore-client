import { HttpResponse } from 'msw';
import { endpoint, missing, invalid, error, paged, match } from './http';
import { productId, now, future, audit } from './data';
import type { AdminUser } from '../lib/types';
import type { State } from './data';

const dangerous = { dangerous: true };
const userFor = (state: State, id: unknown) => state.users.find((u) => u.id === id);
const product = {
  id: productId,
  sku: 'mock-free',
  name: '30日王国',
  kind: 'free',
  platforms: ['android', 'windows'],
};
function update(
  path: string,
  fn: (u: AdminUser, b: Record<string, unknown>) => Response | void,
  options: { dangerous?: boolean } = {},
) {
  return endpoint(
    'post',
    '/users/:id/' + path,
    async (state, { params, request }) => {
      const u = userFor(state, params.id);
      if (!u) return missing();
      const body = await request.text();
      const result = fn(u, body ? (JSON.parse(body) as Record<string, unknown>) : {});
      if (result) return result;
      audit(state, path, u.id);
      return HttpResponse.json(u);
    },
    options,
  );
}
const staffDomain = 'store.example';
let issues = 0;
function issue(u: AdminUser) {
  const expires_at = future(7 * 86400000);
  u.initial_password = { state: 'issued', expires_at };
  return { user: u, initial_password: 'mock-pass-000' + ++issues, expires_at };
}
export const userHandlers = [
  endpoint('get', '/users', (state, { request }) => {
    const q = new URL(request.url).searchParams.get('q');
    const rows = state.users
      .filter((u) => [u.id, u.email, u.display_name].some((v) => match(v, q)))
      .map(({ id, email, display_name, status, created_at, is_staff }) => ({
        id,
        email: is_staff ? email : email.replace(/^(.{1,2}).*@/, '$1***@'),
        display_name,
        status,
        created_at,
      }));
    return HttpResponse.json(paged(rows, request));
  }),
  endpoint(
    'post',
    '/users',
    async (state, { request }) => {
      const b = (await request.json()) as {
        mailbox: string;
        display_name: string;
      };
      if (!/^[a-z0-9._-]+$/.test(b.mailbox ?? '') || !b.display_name?.trim()) return invalid();
      const email = b.mailbox + '@' + staffDomain;
      if (state.users.some((u) => u.email === email))
        return error(409, 'email_taken', 'このアドレスは使われています');
      const row: AdminUser = {
        ...structuredClone(state.users[0]),
        id: crypto.randomUUID(),
        email,
        display_name: b.display_name,
        is_staff: true,
        own_domain: true,
        created_at: now(),
      };
      state.users.push(row);
      audit(state, 'user.staff_created', row.id);
      return HttpResponse.json(issue(row), { status: 201 });
    },
    dangerous,
  ),
  endpoint(
    'post',
    '/users/:id/initial-password',
    (state, { params }) => {
      const row = userFor(state, params.id);
      if (!row) return missing();
      if (!row.initial_password || row.initial_password.state === 'done')
        return error(409, 'invalid_state', 'この状態では実行できません');
      audit(state, 'user.initial_password_issued', row.id);
      return HttpResponse.json(issue(row));
    },
    dangerous,
  ),
  endpoint('get', '/users/staff-domain', () => HttpResponse.json({ domain: staffDomain })),
  endpoint('get', '/users/:id', (state, { params }) => {
    const row = userFor(state, params.id);
    if (row) audit(state, 'user.viewed', row.id);
    return row ? HttpResponse.json(row) : missing();
  }),
  endpoint('get', '/products', (state, { request }) => {
    const appId = new URL(request.url).searchParams.get('app_id');
    return HttpResponse.json({ items: state.apps.some((a) => a.id === appId) ? [product] : [] });
  }),
  update(
    'birth-date',
    (u, b) => {
      if (
        typeof b.birth_date !== 'string' ||
        !/^\d{4}-\d{2}-\d{2}$/.test(b.birth_date) ||
        typeof b.reason !== 'string' ||
        !b.reason.trim()
      )
        return invalid();
      const today = new Date(Date.now() + 9 * 3600000).toISOString().slice(0, 10);
      const age =
        Number(today.slice(0, 4)) -
        Number(b.birth_date.slice(0, 4)) -
        Number(today.slice(5) < b.birth_date.slice(5));
      if (age < 0 || age > 120 || b.birth_date >= today) return invalid();
      u.age_band =
        age < 13
          ? 'u13'
          : age < 18
            ? '13_17'
            : age < 25
              ? '18_24'
              : age < 35
                ? '25_34'
                : age < 45
                  ? '35_44'
                  : age < 55
                    ? '45_54'
                    : '55p';
    },
    dangerous,
  ),
  update('unlock', (u) => {
    u.locked_until = null;
  }),
  update('download-suspension', (u, b) => {
    if (b.action === 'lift') u.download_suspended_until = null;
    else if (
      b.action === 'extend' &&
      typeof b.hours === 'number' &&
      b.hours > 0 &&
      typeof b.reason === 'string' &&
      b.reason.trim()
    ) {
      u.download_suspended_until = future(b.hours * 3600000);
    } else return invalid();
  }),
  update('tester', (u, b) => {
    if (typeof b.is_tester !== 'boolean') return invalid();
    u.is_tester = b.is_tester;
  }),
  update(
    'staff',
    (u, b) => {
      if (typeof b.is_staff !== 'boolean') return invalid();
      u.is_staff = b.is_staff;
    },
    dangerous,
  ),
  update('sessions/revoke-all', (u) => {
    u.sessions = [];
  }),
  update(
    'suspend',
    (u, b) => {
      if (typeof b.reason !== 'string' || !b.reason.trim())
        return error(400, 'reason_required', '理由が必要です');
      u.status = 'suspended';
    },
    dangerous,
  ),
  update(
    'unsuspend',
    (u) => {
      u.status = 'active';
    },
    dangerous,
  ),
  endpoint(
    'post',
    '/users/:id/entitlements',
    async (state, { params, request }) => {
      const row = userFor(state, params.id);
      if (!row) return missing();
      const b = (await request.json()) as { product_id: string; reason: string };
      if (!b.reason?.trim()) return error(400, 'reason_required', '理由が必要です');
      if (b.product_id !== productId) return missing();
      if (!row.entitlements.some((e) => e.product.id === productId && e.status === 'active')) {
        row.entitlements.push({
          id: crypto.randomUUID(),
          product: { id: product.id, sku: product.sku, name: product.name },
          source: 'admin',
          status: 'active',
          revoke_reason: null,
          granted_at: now(),
          revoked_at: null,
        });
      }
      audit(state, 'grant', row.id);
      return HttpResponse.json(row, { status: 201 });
    },
    dangerous,
  ),
  endpoint(
    'post',
    '/entitlements/:id/revoke',
    async (state, { params, request }) => {
      const row = state.users.find((u) => u.entitlements.some((e) => e.id === params.id));
      const ent = row?.entitlements.find((e) => e.id === params.id);
      if (!row || !ent) return missing();
      const b = (await request.json()) as { reason: string };
      if (!b.reason?.trim()) return error(400, 'reason_required', '理由が必要です');
      ent.status = 'revoked';
      ent.revoke_reason = b.reason;
      ent.revoked_at = now();
      audit(state, 'revoke', ent.id);
      return HttpResponse.json(row);
    },
    dangerous,
  ),
];
