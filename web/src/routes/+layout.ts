import { request, refreshMe } from '$lib/session';

export const ssr = false;
export const prerender = false;
export async function load() {
  if (import.meta.env.MODE === 'mock') {
    const { startMock } = await import('../mocks/browser');
    await startMock();
  }
  await refreshMe();
  const genres = await request<{ items: { id: string; name: string }[] }>('/v1/genres');
  return { navGenres: genres.items };
}

