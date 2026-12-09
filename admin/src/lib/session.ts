import { writable, get } from 'svelte/store';
import { goto } from '$app/navigation';
import { api, AdminError } from './api';
import { needsTotpAgain } from './model';
import type { AdminSession } from './types';

export const session = writable<AdminSession>({
  authenticated: false,
  admin: null,
  totp_fresh_until: null,
});
export const totpRequest = writable<{ resolve: () => void; reject: (error: Error) => void } | null>(
  null,
);
export function errorMessage(e: unknown) {
  return e instanceof Error ? e.message : '通信エラー';
}
export async function refreshSession() {
  const value = await api<AdminSession>('/admin/v1/session');
  session.set(value);
  return value;
}
export async function requireSession() {
  const value = await refreshSession();
  if (!value.authenticated) {
    await goto('/admin/login');
    throw Error('ログインしてください');
  }
  return value;
}
export async function confirmTotp(code: string) {
  const result = await api<{ totp_fresh_until: string }>('/admin/v1/totp/confirm', 'POST', {
    code,
  });
  session.update((s) => ({ ...s, totp_fresh_until: result.totp_fresh_until }));
}
async function expire() {
  session.set({ authenticated: false, admin: null, totp_fresh_until: null });
  const pending = get(totpRequest);
  totpRequest.set(null);
  pending?.reject(Error('セッションが失効しました'));
  await goto('/admin/login');
}
export async function request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      return await api<T>(path, method, body);
    } catch (e) {
      if (!(e instanceof AdminError)) throw e;
      if (e.status === 401 && e.code === 'unauthenticated') {
        await expire();
        throw e;
      }
      if (!needsTotpAgain(e.status, e.code) || attempt > 0) throw e;
      if (get(totpRequest)) throw Error('別の確認操作が進行中です');
      await new Promise<void>((resolve, reject) => totpRequest.set({ resolve, reject }));
    }
  }
  throw Error('再認証できませんでした');
}
