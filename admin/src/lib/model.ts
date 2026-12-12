import type { ReleaseAction } from './types';

export const actionNames: Record<ReleaseAction, string> = {
  start_testing: 'テスト配信開始',
  approve: '本番承認',
  pause: '一時停止',
  resume: '再開',
  halt: '停止',
  rollback: '戻す',
  complete: '今すぐ全員に公開',
};
export function releaseActions(actions: readonly ReleaseAction[], state?: string) {
  return actions.filter(
    (action) => action !== 'rollback' && (action !== 'complete' || state === 'rolling'),
  );
}
export function validTotp(code: string) {
  return /^[0-9]{6}$/.test(code);
}
export function validReason(reason: string) {
  return reason.trim().length > 0;
}
export function query(filters: Record<string, string>) {
  return new URLSearchParams(Object.entries(filters).filter(([, v]) => v)).toString();
}
export function ticketQuery(status: string, category: string, priority = '', q = '') {
  return query({ status, category, priority, q });
}
export function securityQuery(severity: string, kind = '', handled = '') {
  return query({ severity, kind, handled });
}
export function auditQuery(filters: {
  actor_type: string;
  action: string;
  target_id?: string;
  from: string;
  to: string;
}) {
  return query({ ...filters, target_id: filters.target_id ?? '' });
}
export function rolloutLabel(percent: number, nextAt: string | null) {
  return { progress: percent + '%', next: percent === 100 ? '完了' : (nextAt ?? '—') };
}
export function needsTotpAgain(status: number, code = 'totp_required') {
  return status === 403 && code === 'totp_required';
}

// HTML pattern の v フラグでもハイフンをリテラルとして扱う。
export const slugPattern = '[a-z0-9][a-z0-9\\-]{1,40}';
export function validSlug(value: string) {
  return new RegExp('^(?:' + slugPattern + ')$').test(value);
}
