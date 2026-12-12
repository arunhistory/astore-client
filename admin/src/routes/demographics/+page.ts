import { request, requireSession } from '$lib/session';
import type { AdminApp } from '$lib/types';
import type { PageLoad } from './$types';
export const load:PageLoad = async ({parent}) => {
  await parent();
  await requireSession();
  const result=await request<{items:AdminApp[]}>('/admin/v1/apps');
  return {apps:result.items};
};
