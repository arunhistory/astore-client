import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { AdminUser, AdminApp, Platform } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const user = await request<AdminUser>('/admin/v1/users/' + encodeURIComponent(params.id));
  const apps = (await request<{ items: AdminApp[] }>('/admin/v1/apps')).items;
  const products = (
    await Promise.all(
      apps.map((app) =>
        request<{
          items: { id: string; sku: string; name: string; kind: string; platforms: Platform[] }[];
        }>('/admin/v1/products?app_id=' + app.id),
      ),
    )
  ).flatMap((x) => x.items);
  return { user, products };
};
