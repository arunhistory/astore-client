import { request } from '$lib/session';
import type { LegalDoc } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent }) => {
  const { config } = await parent();
  if (!config.signup_enabled) return { docs: [] };
  return { docs: (await request<{ items: LegalDoc[] }>('/v1/legal/required')).items };
};
