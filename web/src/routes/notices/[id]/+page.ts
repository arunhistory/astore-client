import { pageRequest as request } from '$lib/page-request';
import type { Notice } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  return { result: await request<Notice>('/v1/notices/' + encodeURIComponent(params.id)) };
};
