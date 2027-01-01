import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { AdminSubscription } from '$lib/subscriptions-admin';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const q = new URLSearchParams();
  for (const key of ['status', 'user_id']) {
    const v = url.searchParams.get(key);
    if (v) q.set(key, v);
  }
  const [list, config] = await Promise.all([
    request<{ items: AdminSubscription[] }>('/admin/v1/payments/subscriptions?' + q.toString()),
    request<{ payments?: Record<string, unknown> }>('/admin/v1/client-config'),
  ]);
  return { items: list.items, payments: config.payments ?? null, filters: Object.fromEntries(q) };
};
