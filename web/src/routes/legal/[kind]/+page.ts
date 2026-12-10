import { pageRequest as request } from '$lib/page-request';
import type { LegalDoc } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  return { result: await request<LegalDoc>('/v1/legal/' + encodeURIComponent(params.kind)) };
};
