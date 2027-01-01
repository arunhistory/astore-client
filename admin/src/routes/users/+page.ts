import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { Page, AdminUserSummary } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const [result, staff] = await Promise.all([
    request<Page<AdminUserSummary>>('/admin/v1/users?' + url.searchParams),
    request<{ domain: string }>('/admin/v1/users/staff-domain'),
  ]);
  return { result, domain: staff.domain };
};
