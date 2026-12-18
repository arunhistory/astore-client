import { request } from '$lib/session';
import type { AppSummary, Page } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ url, parent }) => {
  const layout = await parent();
  const query = new URLSearchParams(url.searchParams);
  const featured = query.get('list') === 'featured';
  query.delete('list');
  const apps = await (
    featured
      ? request<{ featured: AppSummary[] }>('/v1/apps/featured').then((result) => ({
          items: result.featured,
          next_cursor: null,
        }))
      : request<Page<AppSummary>>('/v1/apps?' + query)
  );
  return {
    apps,
    genres: { items: layout.navGenres },
    query: Object.fromEntries(url.searchParams),
  };
};
