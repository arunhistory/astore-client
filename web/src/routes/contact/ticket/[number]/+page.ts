import { pageRequest as request } from '$lib/page-request';
import type { TicketView } from '$lib/types';
import type { PageLoad } from './$types';
export const load: PageLoad = async ({ parent, params, url }) => {
  await parent();
  const key = url.searchParams.get('key');
  return {
    key,
    ticket: await request<TicketView>(
      '/v1/support/tickets/' +
        encodeURIComponent(params.number) +
        (key ? '?' + new URLSearchParams({ key }) : ''),
    ),
  };
};
