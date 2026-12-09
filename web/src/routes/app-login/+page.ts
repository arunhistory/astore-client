import { redirect } from '@sveltejs/kit';
import { get } from 'svelte/store';
import { me } from '$lib/session';
import { appParam } from '$lib/store-app';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  const state = url.searchParams.get('state');
  const challenge = url.searchParams.get('challenge');
  if (!appParam(state) || !appParam(challenge)) return { state: null, challenge: null };
  if (!get(me)) {
    redirect(303, '/login?return_to=' + encodeURIComponent(url.pathname + url.search));
  }
  return { state, challenge };
};
