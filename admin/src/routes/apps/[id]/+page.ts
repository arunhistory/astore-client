import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { AdminApp } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return { result: await request<AdminApp>('/admin/v1/apps/' + encodeURIComponent(params.id)) };
};
