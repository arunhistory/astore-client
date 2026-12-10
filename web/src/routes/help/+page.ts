import { pageRequest as request } from '$lib/page-request';
import type { Faq, Page } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, url }) => {
  await parent();
  return { result: await request<Page<Faq>>('/v1/faqs?' + url.searchParams) };
};
