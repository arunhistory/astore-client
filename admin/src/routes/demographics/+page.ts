import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { request, session } from '$lib/session';
import type { AdminApp } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const result = await request<{ items: AdminApp[] }>('/admin/v1/apps');
  return { apps: result.items };
};
