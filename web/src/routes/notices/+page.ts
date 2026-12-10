import { pageRequest as request } from '$lib/page-request';
import type { Notice, Page } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  return { result: await request<Page<Notice>>('/v1/notices?' + url.searchParams) };
};
