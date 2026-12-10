import { pageRequest as request } from '$lib/page-request';
import { me } from '$lib/session';
import { get } from 'svelte/store';
import type { AppSummary, Page, LibraryItem } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ url, parent }) => {
  const layout = await parent();
  const [apps, library] = await Promise.all([
    request<Page<AppSummary>>('/v1/apps?' + url.searchParams),
    get(me) ? request<{ items: LibraryItem[] }>('/v1/library') : Promise.resolve({ items: [] }),
  ]);
  return {
    apps,
    genres: { items: layout.navGenres },
    query: Object.fromEntries(url.searchParams),
    owned: library.items.map((item) => item.app.slug),
  };
};
