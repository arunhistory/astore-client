import { it, expect, vi } from 'vitest';
import { api, ApiError, retryDelay } from './api';

function response(status: number, code = 'busy', retry?: string, bodyRetry: number | null = null) {
  return new Response(
    JSON.stringify({ error: { code, message: 'エラー', retry_after: bodyRetry } }),
    {
      status,
      headers: retry === undefined ? {} : { 'Retry-After': retry },
    },
  );
}
const ok = () => new Response('{}');
const cookie = () => '__Host-astore_csrf=test-token';
const sleep = async () => {};
it('WP4-U01 更新にCSRFを付与', async () => {
  const f = vi.fn<typeof fetch>(async () => ok());
  await api('/v1/me', { method: 'PATCH' }, { fetcher: f, cookie });
  expect(new Headers(f.mock.calls[0]?.[1]?.headers).get('X-CSRF-Token')).toBe('test-token');
});
it('WP4-U02 GETにCSRFを付けない', async () => {
  const f = vi.fn<typeof fetch>(async () => ok());
  await api('/v1/me', {}, { fetcher: f, cookie });
  expect(new Headers(f.mock.calls[0]?.[1]?.headers).has('X-CSRF-Token')).toBe(false);
});
it.each([
  ['WP4-U03', 401, 'unauthenticated'],
  ['WP4-U04', 403, 'no_entitlement'],
  ['WP4-U05', 404, 'not_found'],
  ['WP4-U06', 409, 'conflict'],
  ['WP4-U07', 429, 'rate_limited'],
  ['WP4-U08', 503, 'busy'],
] as const)('%s', async (id, status, code) => {
  expect(id).toMatch(/^WP4-U0[3-8]$/);
  await expect(
    api('/v1/me', {}, { fetcher: async () => response(status, code), sleep }),
  ).rejects.toMatchObject({ status, detail: { code, message: 'エラー' } });
});
it('WP4-U09 再試行最大5回', async () => {
  const f = vi.fn(async () => response(503, 'busy', '1'));
  await expect(api('/v1/me', {}, { fetcher: f, sleep, random: () => 0 })).rejects.toBeInstanceOf(
    ApiError,
  );
  expect(f).toHaveBeenCalledTimes(6);
});
it('WP4-U10 揺らぎ範囲', () => {
  expect(retryDelay(10, () => 0)).toBe(10000);
  expect(retryDelay(10, () => 1)).toBe(12000);
});
it('WP4-U11 成功で停止', async () => {
  const f = vi
    .fn<typeof fetch>()
    .mockImplementationOnce(async () => response(429, 'rate_limited', '1'))
    .mockImplementationOnce(async () => ok());
  await api('/v1/me', {}, { fetcher: f, sleep });
  expect(f).toHaveBeenCalledTimes(2);
});
it('WP4-X07 Retry-Afterの優先順位', async () => {
  const f = vi
    .fn<typeof fetch>()
    .mockImplementationOnce(async () => response(429, 'rate_limited', '2', 9))
    .mockImplementationOnce(async () => response(503, 'busy', undefined, 3))
    .mockImplementationOnce(async () => response(503, 'busy'))
    .mockImplementationOnce(async () => ok());
  const wait = vi.fn(async () => {});
  await api('/v1/me', {}, { fetcher: f, sleep: wait, random: () => 0 });
  expect(wait.mock.calls).toEqual([[2000], [3000], [5000]]);
});
