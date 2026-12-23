import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import { segment } from '$lib/api';
import type { CrashGroup } from '$lib/wp30';
import type { PageLoad } from './$types';

type Count = { key: string; count: number };
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  return await request<{ group: CrashGroup; by_version: Count[]; by_os: Count[] }>(
    '/admin/v1/crash-groups/' + segment(params.fp),
  );
};
