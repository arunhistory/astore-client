import type { ErrorBody, DownloadTicket } from './types';
import { hasUnsafePathChar, validateDownloadURL } from './model';

export class ApiError extends Error {
  constructor(
    public status: number,
    public detail: ErrorBody['error'],
  ) {
    super(detail.message);
    this.name = 'ApiError';
  }
}

export const csrfToken = (cookie: string) =>
  cookie
    .split(';')
    .map((v) => v.trim())
    .find((v) => v.startsWith('__Host-astore_csrf='))
    ?.slice('__Host-astore_csrf='.length);
export const retryDelay = (seconds: number, random = Math.random) =>
  Math.max(0, seconds) * 1000 * (1 + 0.2 * random());

type Options = {
  fetcher?: typeof fetch;
  cookie?: () => string;
  sleep?: (ms: number) => Promise<void>;
  random?: () => number;
  onRetry?: (seconds: number) => void;
};

export async function api<T>(path: string, init: RequestInit = {}, opts: Options = {}): Promise<T> {
  if (
    !path.startsWith('/v1/') ||
    hasUnsafePathChar(path) ||
    !new URL(path, 'https://astore.invalid').pathname.startsWith('/v1/')
  ) {
    throw new Error('APIパスが不正です');
  }
  const headers = new Headers(init.headers);
  const method = (init.method ?? 'GET').toUpperCase();
  if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
    const token = csrfToken(
      opts.cookie?.() ?? (typeof document === 'undefined' ? '' : document.cookie),
    );
    headers.delete('X-CSRF-Token');
    if (token) headers.set('X-CSRF-Token', token);
  }
  if (init.body && !(init.body instanceof FormData))
    headers.set('Content-Type', 'application/json');
  const request = opts.fetcher ?? fetch;
  const sleep = opts.sleep ?? ((ms) => new Promise((resolve) => setTimeout(resolve, ms)));
  for (let attempt = 0; ; attempt++) {
    if (init.signal?.aborted) throw init.signal.reason;
    const res = await request(path, { ...init, method, headers, credentials: 'same-origin' });
    if (res.ok) {
      const text = await res.text();
      return (text ? JSON.parse(text) : undefined) as T;
    }
    let detail: ErrorBody['error'];
    try {
      detail = (await res.json()).error;
      if (!detail || typeof detail.message !== 'string') throw Error();
    } catch {
      detail = { code: '', message: '通信エラー (' + res.status + ')', retry_after: null };
    }
    const h = res.headers.get('Retry-After');
    const parsed =
      h === null
        ? NaN
        : /^\d+$/.test(h)
          ? Number(h)
          : Math.max(0, (Date.parse(h) - Date.now()) / 1000);
    const seconds = Number.isFinite(parsed) ? parsed : (detail.retry_after ?? 5);
    // 確認メール再送の429は待機・再送せず、サーバーの案内を直ちに表示する。
    const verification = [
      '/v1/me/reauth/verify',
      '/v1/auth/login/verify',
      '/v1/auth/login/initial-password',
      '/v1/auth/password-reset/confirm',
      '/v1/me/email/confirm',
    ].includes(path);
    const reviewWrite =
      method !== 'GET' && (path.startsWith('/v1/reviews/') || path.endsWith('/reviews/mine'));
    const showResendLimit =
      [
        '/v1/auth/resend-verification',
        '/v1/auth/login',
        '/v1/me/reauth',
        '/v1/auth/reauth',
        '/v1/auth/login/verify',
        '/v1/me/reauth/verify',
      ].includes(path) && res.status === 429;
    if (
      !verification &&
      !reviewWrite &&
      !showResendLimit &&
      detail.code !== 'mail_unavailable' &&
      (res.status === 429 || res.status === 503) &&
      attempt < 5
    ) {
      const ms = retryDelay(seconds, opts.random);
      opts.onRetry?.(Math.ceil(ms / 1000));
      await sleep(ms);
      continue;
    }
    throw new ApiError(res.status, detail);
  }
}

export const json = (method: string, body?: unknown): RequestInit => ({
  method,
  ...(body === undefined ? {} : { body: JSON.stringify(body) }),
});

export async function requestDeletion(challengeId: string, send: typeof api = api, code?: string) {
  if (!challengeId || !code || !/^\d{6}$/.test(code)) throw Error('確認コードを入力してください');
  await send('/v1/me/reauth/verify', json('POST', { challenge_id: challengeId, code }));
  return send<{ status: 'delete_pending'; purge_at: string }>('/v1/me/delete', json('POST'));
}

export async function issueDownload(releaseFileId: string, send: typeof api = api) {
  if (!releaseFileId) throw Error('ダウンロードIDがありません');
  const result = await send<DownloadTicket>(
    '/v1/downloads',
    json('POST', { release_file_id: releaseFileId }),
  );
  validateDownloadURL(result.url);
  return result;
}
