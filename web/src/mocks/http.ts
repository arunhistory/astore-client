import { HttpResponse } from 'msw';
import { token } from './data';
import type { ErrorBody, Page } from '../lib/types';

const csrfName = '__Host-astore_csrf';
export function ensureCsrf() {
  let value = document.cookie
    .split('; ')
    .find((c) => c.startsWith(csrfName + '='))
    ?.split('=')[1];
  if (!value) {
    value = token();
    document.cookie = csrfName + '=' + value + '; Secure; SameSite=Lax; Path=/';
  }
  return value;
}
export function error(
  status: number,
  code: string,
  message: string,
  retry: number | null = null,
  fields?: Record<string, string>,
) {
  const data: ErrorBody = {
    error: { code, message, retry_after: retry, ...(fields ? { fields } : {}) },
  };
  return HttpResponse.json(data, {
    status,
    headers: retry !== null ? { 'Retry-After': String(retry) } : {},
  });
}
export function guard(request: Request) {
  const value = ensureCsrf();
  if (['POST', 'PATCH', 'PUT', 'DELETE'].includes(request.method)) {
    const origin = request.headers.get('Origin');
    if (request.headers.get('X-CSRF-Token') !== value || (origin && origin !== location.origin)) {
      return error(403, 'csrf', 'CSRF検証に失敗しました');
    }
  }
}
export function paged<T>(items: T[], request: Request): Page<T> {
  const params = new URL(request.url).searchParams;
  const offset = Number(params.get('cursor') ?? 0);
  const limit = Math.min(50, Math.max(1, Number(params.get('limit') ?? 20)));
  const start = Number.isSafeInteger(offset) && offset >= 0 ? offset : 0;
  return {
    items: items.slice(start, start + limit),
    next_cursor: start + limit < items.length ? String(start + limit) : null,
  };
}
