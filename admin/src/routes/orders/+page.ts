import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { AdminOrder } from '$lib/payments-admin';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const q = new URLSearchParams();
  for (const key of ['status', 'from', 'to', 'user_id', 'product_id', 'review']) {
    const v = url.searchParams.get(key);
    if (v) q.set(key, v);
  }
  return {
    filters: Object.fromEntries(q),
    items: (await request<{ items: AdminOrder[] }>('/admin/v1/payments/orders?' + q.toString()))
      .items,
  };
};
