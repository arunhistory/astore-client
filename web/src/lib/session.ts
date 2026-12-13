import { writable } from 'svelte/store';
import { api, ApiError } from './api';
import type { Me } from './types';

export const me = writable<Me | null>(null);
export const notice = writable('');
export const request: typeof api = (path, init, options) =>
  api(path, init, {
    onRetry: (seconds) => notice.set('混雑しています。' + seconds + '秒後に自動で再試行します'),
    ...options,
  });

export async function refreshMe() {
  try {
    const user = await request<Me>('/v1/me');
    me.set(user);
    return user;
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) {
      me.set(null);
      return null;
    }
    throw e;
  }
}
export function errorMessage(e: unknown) {
  if (e instanceof ApiError && e.detail.code === 'disposable_email')
    return 'このメールアドレスは使えません。普段お使いのアドレスで登録してください';
  return e instanceof Error ? e.message : '通信エラー';
}
