import { redirect } from '@sveltejs/kit';
import { get } from 'svelte/store';
import { pageRequest as request } from '$lib/page-request';
import { me } from '$lib/session';
import type { LibraryItem } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(me)) redirect(303, '/login?return_to=/library');
  return { library: (await request<{ items: LibraryItem[] }>('/v1/library')).items };
};
