import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { AccountRecovery } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const status = url.searchParams.get('status') ?? 'pending';
  const result = await request<{ items: AccountRecovery[] }>(
    '/admin/v1/account-recoveries?status=' + encodeURIComponent(status),
  );
  return { status, items: result.items };
};
