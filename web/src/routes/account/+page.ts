import { redirect } from '@sveltejs/kit';
import { get } from 'svelte/store';
import { pageRequest as request } from '$lib/page-request';
import { me } from '$lib/session';
import type { SessionItem, LegalDoc } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  const user = get(me);
  if (!user) redirect(303, '/login?return_to=/account');
  return {
    user,
    sessions: (await request<{ items: SessionItem[] }>('/v1/me/sessions')).items,
    docs: await Promise.all(
      user.consent_required.map((kind) => request<LegalDoc>('/v1/legal/' + kind)),
    ),
  };
};
