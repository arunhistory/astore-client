import { refreshSession } from '$lib/session';
export const ssr = false;
export const prerender = false;
export async function load() {
  if (import.meta.env.MODE === 'mock') {
    const { startMock } = await import('../mocks/browser');
    await startMock();
  }
  await refreshSession();
}
