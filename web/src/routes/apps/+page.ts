import { request } from '$lib/session';
import type { AppSummary, Page } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ url, parent }) => {
  await parent();
  return {
    apps: await request<Page<AppSummary>>('/v1/apps?' + url.searchParams),
    genres: await request<{ items: { id: string; name: string }[] }>('/v1/genres'),
    query: Object.fromEntries(url.searchParams),
  };
};
