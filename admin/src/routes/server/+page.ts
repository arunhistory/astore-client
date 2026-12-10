import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { ServerStatus } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return { result: await request<ServerStatus>('/admin/v1/server-status?' + url.searchParams) };
};
