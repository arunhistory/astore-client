import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { pageRequest as request } from '$lib/page-request';
import { session } from '$lib/session';
import type { AdminApp, AdminRelease, ImportJob, Platform, RollbackCandidate } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const id = encodeURIComponent(params.id);
  return {
    id,
    app: await request<AdminApp>('/admin/v1/apps/' + id),
    result: await request<{
      items: AdminRelease[];
      rollback_candidate: Partial<Record<Platform, RollbackCandidate | null>>;
    }>('/admin/v1/apps/' + id + '/releases'),
    failedImports: (
      await request<{ items: ImportJob[] }>('/admin/v1/apps/' + id + '/import-jobs?status=failed')
    ).items,
    github: await request<{
      items: {
        id: number;
        tag: string;
        name: string;
        published_at: string;
        assets: { name: string; size: number }[];
        imported: boolean;
      }[];
    }>('/admin/v1/apps/' + id + '/github-releases'),
  };
};
