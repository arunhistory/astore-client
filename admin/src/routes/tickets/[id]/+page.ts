import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { AdminTicket } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return {
    result: await request<AdminTicket>('/admin/v1/tickets/' + encodeURIComponent(params.id)),
  };
};
