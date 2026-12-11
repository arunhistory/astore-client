import { request } from '$lib/session';
import type { Home } from '$lib/driven';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ parent }) => {
  await parent();
  const home = await request<Home>('/v1/app/home?platform=pc');
  return { home };
};
