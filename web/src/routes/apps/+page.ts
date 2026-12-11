import { request, me } from '$lib/session';
import { get } from 'svelte/store';
import type { AppSummary, Page, LibraryItem } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ url, parent }) => {
  const layout = await parent();
  const query = new URLSearchParams(url.searchParams);
  const featured = query.get('list') === 'featured';
  query.delete('list');
  const [apps, library] = await Promise.all([
    featured
      ? request<{ featured: AppSummary[] }>('/v1/apps/featured').then((result) => ({
          items: result.featured,
          next_cursor: null,
        }))
      : request<Page<AppSummary>>('/v1/apps?' + query),
    get(me) ? request<{ items: LibraryItem[] }>('/v1/library') : Promise.resolve({ items: [] }),
  ]);
  return {
    apps,
    genres: { items: layout.navGenres },
    query: Object.fromEntries(url.searchParams),
    owned: library.items.map((item) => item.app.slug),
  };
};
