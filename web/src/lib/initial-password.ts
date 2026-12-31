import { validPassword } from './model';
import t from './i18n/ja.json';

/** 最初のパスワード変更で、送る前に見せる案内。空なら送れる。 */
export function initialProblem(password: string, confirmation: string) {
  if (!validPassword(password)) return t['initial.length'];
  if (!confirmation) return t['initial.again'];
  if (password !== confirmation) return t['initial.differs'];
  return '';
}
/** 今のアドレスのままなら送らない（変更の申し込みにしない）。 */
export function newEmail(value: string, current: string) {
  const next = value.trim();
  return next && next.toLowerCase() !== current.trim().toLowerCase() ? next : undefined;
}
