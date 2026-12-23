import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { OpsRecord } from '$lib/wp30';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return { items: (await request<{ items: OpsRecord[] }>('/admin/v1/ops-records')).items };
};
