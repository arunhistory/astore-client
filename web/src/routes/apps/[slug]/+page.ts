import { request } from '$lib/session';
import type { AppDetail } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ params, parent }) => {
  await parent();
  return { app: await request<AppDetail>('/v1/apps/' + encodeURIComponent(params.slug)) };
};
