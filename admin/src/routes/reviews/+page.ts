import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import { reviewQuery, type AdminReview, type ReviewTab } from '$lib/wp30';
import type { Page } from '$lib/types';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const raw = url.searchParams.get('tab');
  const tab: ReviewTab = raw === 'review' || raw === 'all' ? raw : 'held';
  const appId = url.searchParams.get('app_id') ?? '';
  return {
    tab,
    appId,
    result: await request<Page<AdminReview>>(
      reviewQuery(tab, appId, url.searchParams.get('cursor') ?? ''),
    ),
  };
};
