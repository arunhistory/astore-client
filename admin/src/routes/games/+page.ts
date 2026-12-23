import { get } from 'svelte/store';
import { redirect } from '@sveltejs/kit';
import { session, request } from '$lib/session';
import { segment } from '$lib/api';
import type { AdminApp } from '$lib/types';
import type { Achievement, Leaderboard } from '$lib/wp30';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  if (!get(session).authenticated) redirect(303, '/admin/login');
  const apps = (await request<{ items: AdminApp[] }>('/admin/v1/apps')).items.filter(
    (a) => !a.is_store,
  );
  const appId = url.searchParams.get('app_id') ?? apps[0]?.id ?? '';
  const tab = url.searchParams.get('tab') === 'leaderboards' ? 'leaderboards' : 'achievements';
  if (!appId) return { apps, appId, tab, achievements: [], leaderboards: [] };
  const [achievements, leaderboards] = await Promise.all([
    request<{ items: Achievement[] }>('/admin/v1/apps/' + segment(appId) + '/achievements'),
    request<{ items: Leaderboard[] }>('/admin/v1/apps/' + segment(appId) + '/leaderboards'),
  ]);
  return { apps, appId, tab, achievements: achievements.items, leaderboards: leaderboards.items };
};
