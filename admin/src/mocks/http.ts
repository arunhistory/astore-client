import { http, HttpResponse } from 'msw';
import type { ErrorBody, Page } from '../lib/types';
import { read, save, anonymous } from './data';
import type { State } from './data';

type Context = { request: Request; params: Record<string, string | readonly string[] | undefined> };
type Resolver = (state: State, ctx: Context) => Response | Promise<Response>;
const name = '__Host-astore_admin_csrf';

function csrf() {
  let value = document.cookie
    .split('; ')
    .find((c) => c.startsWith(name + '='))
    ?.split('=')[1];
  if (!value) {
    value = crypto.randomUUID();
    document.cookie = name + '=' + value + '; Secure; SameSite=Strict; Path=/';
  }
  return value;
}
export function error(status: number, code: string, message: string) {
  const value: ErrorBody = { error: { code, message, retry_after: null } };
  return HttpResponse.json(value, { status });
}
export const missing = () => error(404, 'not_found', '見つかりません');
export const invalid = () => error(400, 'invalid_request', '入力を確認してください');
export const conflict = () => error(409, 'invalid_state', '現在の状態では操作できません');
export function paged<T>(items: T[], request: Request): Page<T> {
  const q = new URL(request.url).searchParams;
  const offset = Number(q.get('cursor') ?? 0);
  const limit = Math.min(50, Math.max(1, Number(q.get('limit') ?? 20)));
  const start = Number.isSafeInteger(offset) && offset >= 0 ? offset : 0;
  return {
    items: items.slice(start, start + limit),
    next_cursor: start + limit < items.length ? String(start + limit) : null,
  };
}
export function endpoint(
  method: 'get' | 'post' | 'patch' | 'put' | 'delete',
  path: string,
  fn: Resolver,
  options: { public?: boolean; dangerous?: boolean } = {},
) {
  return http[method]('/admin/v1' + path, async (ctx) => {
    const value = csrf();
    const state = read();
    if (Date.now() - state.lastActivity > 1800000) {
      state.session = anonymous;
      save(state);
    }
    if (!options.public && !state.session.authenticated)
      return error(401, 'unauthenticated', 'ログインしてください');
    if (method !== 'get') {
      const origin = ctx.request.headers.get('Origin');
      if (
        ctx.request.headers.get('X-CSRF-Token') !== value ||
        (origin && origin !== location.origin)
      ) {
        return error(403, 'csrf', 'CSRF検証に失敗しました');
      }
    }
    if (options.dangerous && !(Date.parse(state.session.totp_fresh_until ?? '') > Date.now())) {
      return error(403, 'totp_required', 'TOTPを再入力してください');
    }
    const result = await fn(state, ctx);
    if (state.session.authenticated) state.lastActivity = Date.now();
    save(state);
    return result;
  });
}
export function match(value: unknown, search: string | null) {
  return (
    !search ||
    String(value ?? '')
      .toLowerCase()
      .includes(search.toLowerCase())
  );
}
