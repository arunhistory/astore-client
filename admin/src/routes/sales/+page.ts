import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { LaunchCheck } from '$lib/payment-launch';
import type { Reconciliation, SalesRow } from '$lib/payments-admin';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const q = new URLSearchParams();
  for (const key of ['group', 'from', 'to']) {
    const v = url.searchParams.get(key);
    if (v) q.set(key, v);
  }
  const [checks, config, sales, recon] = await Promise.all([
    request<{ items: LaunchCheck[] }>('/admin/v1/payments/launch-checks'),
    request<{ payments?: { enabled: boolean } }>('/admin/v1/client-config'),
    request<{ items: SalesRow[] }>('/admin/v1/payments/sales?' + q.toString()),
    request<{ items: Reconciliation[] }>('/admin/v1/payments/reconciliations'),
  ]);
  return {
    items: checks.items,
    enabled: config.payments?.enabled === true,
    sales: sales.items,
    reconciliations: recon.items,
    query: q.toString(),
    group: q.get('group') === 'month' ? 'month' : 'day',
  };
};
