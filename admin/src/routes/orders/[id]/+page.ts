import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import { segment } from '$lib/api';
import type { AdminOrder } from '$lib/payments-admin';
import type { PageLoad } from './$types';

type Entitlement = {
  status: string;
  revoke_reason: string | null;
  granted_at: string;
  revoked_at: string | null;
};
type Ledger = {
  currency: string;
  delta: number;
  balance_after: number;
  reason: string;
  created_at: string;
};
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return await request<{ order: AdminOrder; entitlements: Entitlement[]; wallet_ledger: Ledger[] }>(
    '/admin/v1/payments/orders/' + segment(params.id),
  );
};
