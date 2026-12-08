import { request } from '$lib/session';
import type { AppSummary, Notice, Page } from '$lib/types';
export async function load({ parent }: { parent: () => Promise<unknown> }) {
  await parent();
  return {
    catalog: await request<{ featured: AppSummary[]; new_arrivals: AppSummary[] }>(
      '/v1/apps/featured',
    ),
    notices: await request<Page<Notice>>('/v1/notices?limit=5'),
  };
}
