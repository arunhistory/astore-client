import type { AccountRecovery } from './types';

const statusLabels: Record<string, string> = {
  pending: '待ち',
  approved: '承認済み',
  done: '完了',
  rejected: '断った',
  cancelled: '取り消し',
  expired: '期限切れ',
  '': 'すべて',
};
export function recoveryStatusLabel(status: string) {
  return statusLabels[status] ?? status;
}
function mark(value: boolean | null, empty: string) {
  if (value === null) return empty;
  return value ? '合っている' : '合っていない';
}
export function checkRows(c: AccountRecovery['checks']) {
  return [
    { label: '生年月日', value: mark(c.birth_date, '—') },
    { label: '秘密の質問', value: mark(c.answer, '未登録') },
    { label: '登録した月', value: mark(c.signup_month, '—') },
    { label: '使っていたアプリ', value: `${c.apps_matched} / ${c.apps_given} 本が合っている` },
    { label: '機種', value: mark(c.device, '入力なし') },
  ];
}
