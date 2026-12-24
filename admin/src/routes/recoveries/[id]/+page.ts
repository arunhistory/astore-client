import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { AccountRecovery } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return {
    item: await request<AccountRecovery>(
      '/admin/v1/account-recoveries/' + encodeURIComponent(params.id),
    ),
  };
};
