import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { LauncherCatalog } from '$lib/wp30';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const [catalog, config] = await Promise.all([
    request<LauncherCatalog>('/admin/v1/launcher/catalog'),
    request<{ windows_launcher?: { published: boolean; store_url: string } }>(
      '/admin/v1/client-config',
    ),
  ]);
  return {
    catalog,
    launcher: config.windows_launcher ?? { published: false, store_url: '' },
  };
};
