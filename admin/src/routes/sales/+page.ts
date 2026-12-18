import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { LaunchCheck } from '$lib/payment-launch';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const [checks, config] = await Promise.all([
    request<{ items: LaunchCheck[] }>('/admin/v1/payments/launch-checks'),
    request<{ payments?: { enabled: boolean } }>('/admin/v1/client-config'),
  ]);
  return { items: checks.items, enabled: config.payments?.enabled === true };
};
