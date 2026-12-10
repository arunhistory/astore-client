import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { Page, SecurityEvent } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return {
    result: await request<Page<SecurityEvent>>('/admin/v1/security-events?' + url.searchParams),
  };
};
