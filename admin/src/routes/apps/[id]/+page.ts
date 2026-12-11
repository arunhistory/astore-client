import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import type { GitHubStatus } from '$lib/github';
import type { AdminApp } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const [result, github] = await Promise.all([
    request<AdminApp>('/admin/v1/apps/' + encodeURIComponent(params.id)),
    request<GitHubStatus>('/admin/v1/github'),
  ]);
  return { result, github };
};
