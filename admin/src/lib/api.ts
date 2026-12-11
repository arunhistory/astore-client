import type { ErrorBody, ReleaseAction, Platform } from './types';

export class AdminError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public fields: Record<string, string> = {},
  ) {
    super(message);
  }
}
export function csrfToken(cookie: string) {
  return cookie
    .split(';')
    .map((v) => v.trim())
    .find((v) => v.startsWith('__Host-astore_admin_csrf='))
    ?.slice('__Host-astore_admin_csrf='.length);
}
export async function api<T>(
  path: string,
  method = 'GET',
  body?: unknown,
  fetcher = fetch,
): Promise<T> {
  if (
    !path.startsWith('/admin/v1/') ||
    hasUnsafePathChar(path) ||
    !new URL(path, 'https://astore.invalid').pathname.startsWith('/admin/v1/')
  ) {
    throw Error('管理APIパスが不正です');
  }
  const headers = new Headers();
  if (['POST', 'PATCH', 'PUT', 'DELETE'].includes(method)) {
    const token = csrfToken(typeof document === 'undefined' ? '' : document.cookie);
    if (token) headers.set('X-CSRF-Token', token);
  }
  if (body !== undefined && !(body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }
  const res = await fetcher(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body),
  });
  if (!res.ok) {
    const data = (await res.json().catch(() => null)) as ErrorBody | null;
    throw new AdminError(
      res.status,
      data?.error?.code ?? '',
      data?.error?.message ?? '通信エラー',
      data?.error?.fields ?? {},
    );
  }
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
export function segment(id: string) {
  if (!id || !/^[-0-9a-zA-Z_]+$/.test(id)) throw Error('対象IDが不正です');
  return encodeURIComponent(id);
}
export function releasePath(id: string, action: Exclude<ReleaseAction, 'rollback'>) {
  return '/admin/v1/releases/' + segment(id) + '/' + action.replaceAll('_', '-');
}
export function rollbackPath(appId: string) {
  return '/admin/v1/apps/' + segment(appId) + '/rollback';
}
export function rollbackBody(platform: Platform) {
  return { platform };
}

function hasUnsafePathChar(value: string) {
  return Array.from(value).some((char) => {
    const code = char.charCodeAt(0);
    return code <= 32 || code === 127 || code === 92;
  });
}
