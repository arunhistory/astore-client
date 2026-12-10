import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { LegalDoc } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return {
    result: await request<{ items: (LegalDoc & { consent_count: number })[] }>('/admin/v1/legal'),
  };
};
