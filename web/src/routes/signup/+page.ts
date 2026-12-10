import { pageRequest as request } from '$lib/page-request';
import type { LegalDoc } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  await parent();
  return { docs: (await request<{ items: LegalDoc[] }>('/v1/legal/required')).items };
};
