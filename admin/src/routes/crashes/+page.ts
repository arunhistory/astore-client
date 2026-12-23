import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { CrashGroup } from '$lib/wp30';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const q = new URLSearchParams();
  for (const key of ['status', 'app_id', 'version_code', 'cursor']) {
    const v = url.searchParams.get(key);
    if (v) q.set(key, v);
  }
  return {
    status: url.searchParams.get('status') ?? '',
    result: await request<{ items: CrashGroup[]; next_cursor?: string }>(
      '/admin/v1/crash-groups?' + q.toString(),
    ),
  };
};
