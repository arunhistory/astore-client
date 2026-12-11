import { redirect } from '@sveltejs/kit';
import { browserDevice, mobileRedirect } from '$lib/store-app';
import { request, refreshMe } from '$lib/session';
import { publicConfig, type PublicConfig } from '$lib/features';

export const ssr = false;
export const prerender = false;
export async function load({ url }: { url: URL }) {
  const device = browserDevice(navigator.userAgent);
  if (mobileRedirect(url.pathname, device)) redirect(307, '/get-app');
  if (import.meta.env.MODE === 'mock') {
    const { startMock } = await import('../mocks/browser');
    await startMock();
  }
  const config = await request<PublicConfig>('/v1/config');
  publicConfig.set(config);
  await refreshMe();
  const genres = await request<{ items: { id: string; name: string }[] }>('/v1/genres');
  return { navGenres: genres.items, device, config };
}
