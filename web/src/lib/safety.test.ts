import { it, expect, vi } from 'vitest';
import { safeReturn, validateDownloadURL } from './model';
import { api, requestDeletion, issueDownload } from './api';

it('WP4-X01 外部への戻り先を拒否', () => {
  for (const p of ['//outside.example', '/\\outside.example', '/\noutside.example']) {
    expect(safeReturn(p)).toBe('/');
  }
  expect(safeReturn('/apps/kingdom30?q=a')).toBe('/apps/kingdom30?q=a');
});
it('WP4-X02 ダウンロード券以外のURLを拒否', () => {
  expect(validateDownloadURL('/dl/test_123')).toBe('/dl/test_123');
  expect(validateDownloadURL('/dl/payload.signature')).toBe('/dl/payload.signature');
  for (const p of [
    'https://outside.example',
    '//outside.example',
    '/dl/../admin',
    '/dl/test?other=1',
    '/dl/a..b',
    '/dl/.signature',
    '/dl/payload.',
  ]) {
    expect(() => validateDownloadURL(p)).toThrow();
  }
});
it('WP4-X03 確認コードで再認証してから削除予約する', async () => {
  const send = vi.fn(async () => undefined) as unknown as typeof api;
  await requestDeletion('challenge-1', send, '123456');
  expect(send).toHaveBeenNthCalledWith(1, '/v1/me/reauth/verify', {
    method: 'POST',
    body: JSON.stringify({ challenge_id: 'challenge-1', code: '123456' }),
  });
  expect(send).toHaveBeenNthCalledWith(2, '/v1/me/delete', { method: 'POST' });
});
it('WP4-X04 再認証に失敗したら削除要求を送らない', async () => {
  const send = vi.fn(async () => {
    throw Error('再認証失敗');
  });
  await expect(
    requestDeletion('challenge-1', send as unknown as typeof api, '123456'),
  ).rejects.toThrow();
  expect(send).toHaveBeenCalledTimes(1);
  await expect(
    requestDeletion('challenge-1', send as unknown as typeof api, '12a456'),
  ).rejects.toThrow();
  expect(send).toHaveBeenCalledTimes(1);
});
it('WP4-X05 管理APIへのパス逸脱を拒否', async () => {
  const fetcher = vi.fn();
  await expect(api('/v1/../admin/v1/users', {}, { fetcher })).rejects.toThrow();
  expect(fetcher).not.toHaveBeenCalled();
});
it('WP4-X06 ダウンロード要求の応答URLを検証', async () => {
  const send = vi.fn(async () => ({
    url: '//outside.example',
    expires_at: '',
    sha256: '',
    size_bytes: 1,
    filename: 'test',
  }));
  await expect(issueDownload('test', send as unknown as typeof api)).rejects.toThrow();
  expect(send).toHaveBeenCalledWith('/v1/downloads', {
    method: 'POST',
    body: JSON.stringify({ release_file_id: 'test' }),
  });
});
