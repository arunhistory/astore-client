import type { Me, ProfileInput, AppSummary } from './types';
import { ApiError } from './api';
import { safeReturn } from './model';

export const genders = [
  { value: 'male', label: '男性' },
  { value: 'female', label: '女性' },
  { value: 'other', label: 'その他' },
  { value: 'none', label: '回答しない' },
] as const;
export const emptyProfile = (): ProfileInput => ({
  birth_date: '',
  gender: '',
  guardian_consent: false,
});
export function todayJst(now = new Date()) {
  return new Date(now.getTime() + 9 * 3600000).toISOString().slice(0, 10);
}
export function ageAt(date: string, today = todayJst()): number | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || date >= today) return null;
  if (Number(date.slice(0, 4)) < 1900 || Number(date.slice(0, 4)) > 2100) return null;
  const parsed = new Date(date + 'T00:00:00Z');
  if (!Number.isFinite(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) return null;
  const age =
    Number(today.slice(0, 4)) - Number(date.slice(0, 4)) - Number(today.slice(5) < date.slice(5));
  return age >= 0 && age <= 120 ? age : null;
}
export function needsGuardian(date: string, today = todayJst()) {
  const age = ageAt(date, today);
  return age !== null && age < 18;
}
export function profileValid(p: ProfileInput, today = todayJst()) {
  return (
    ageAt(p.birth_date, today) !== null &&
    genders.some((g) => g.value === p.gender) &&
    (!needsGuardian(p.birth_date, today) || p.guardian_consent)
  );
}
export const validCode = (code: string) => /^\d{6}$/.test(code);
export function challengeMessage(e: unknown, fallback: string) {
  if (e instanceof ApiError && typeof e.detail.remaining_attempts === 'number')
    return fallback + '（残り' + e.detail.remaining_attempts + '回）';
  if (e instanceof ApiError && e.detail.code === 'disposable_email')
    return 'このメールアドレスは使えません。普段お使いのアドレスで登録してください';
  return fallback;
}
export function profilePath(me: Pick<Me, 'profile_required'>, target: string) {
  const safe = safeReturn(target);
  return me.profile_required && !safe.startsWith('/account/profile')
    ? '/account/profile?return_to=' + encodeURIComponent(safe)
    : safe;
}
export function shelfItems(result?: { items: AppSummary[] }) {
  return result && result.items.length >= 3 ? result.items : [];
}
