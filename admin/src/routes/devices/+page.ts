import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { AdminDevice } from '$lib/adminDevices';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return { result: await request<{ items: AdminDevice[] }>('/admin/v1/devices') };
};
