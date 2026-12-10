import { pageRequest as request } from '$lib/page-request';
import type { AppDetail } from '$lib/types';
import type { PageLoad } from './$types';

export const load: PageLoad = async ({ params, parent }) => {
  await parent();
  const [app, genres] = await Promise.all([
    request<AppDetail>('/v1/apps/' + encodeURIComponent(params.slug)),
    request<{ items: { id: string; name: string }[] }>('/v1/genres'),
  ]);
  return { app, genres: genres.items };
};
