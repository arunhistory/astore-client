import { pageRequest as request } from '$lib/page-request';
import type { AppSummary, Notice, Page, LibraryItem } from '$lib/types';
import { me } from '$lib/session';
import { get } from 'svelte/store';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  const [catalog, notices, popular, library] = await Promise.all([
    request<{ featured: AppSummary[]; new_arrivals: AppSummary[] }>('/v1/apps/featured'),
    request<Page<Notice>>('/v1/notices?limit=1'),
    request<Page<AppSummary>>('/v1/apps?sort=popular&limit=5'),
    get(me) ? request<{ items: LibraryItem[] }>('/v1/library') : Promise.resolve({ items: [] }),
  ]);
  return { catalog, notices, popular, owned: library.items.map((item) => item.app.slug) };
};
