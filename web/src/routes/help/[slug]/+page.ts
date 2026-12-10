import { pageRequest as request } from '$lib/page-request';
import type { Faq } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params }) => {
  await parent();
  return { result: await request<Faq>('/v1/faqs/' + encodeURIComponent(params.slug)) };
};
