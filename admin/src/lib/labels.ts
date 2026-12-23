import type { PlayProtectWarning } from './types';

// 管理画面の表示専用。APIへ送る値は変更しない。
const labels: Readonly<Record<string, string>> = {
  draft: '下書き',
  coming_soon: '予告中',
  published: '公開',
  hidden: '非公開',
  imported: '取込済み',
  verified: '確認済み',
  rejected: '却下',
  testing: 'テスト配信中',
  rolling: '段階公開中',
  live: '公開中',
  halted: '停止中',
  superseded: '旧版',
  android: 'Android',
  windows: 'Windows',
  macos: 'Mac',
  ios: 'iPhone',
  active: '有効',
  delete_pending: '削除待ち',
  deleted: '削除済み',
  suspended: '停止中',
  // 既存OS表示との互換性。
  mac: 'Mac',
  iphone: 'iPhone',
  unknown: '不明',
  none: '未登録',
  in_review: '審査中',
  registered: '登録済み',
  'android.permission.READ_SMS': 'SMS の読み取り',
  'android.permission.RECEIVE_SMS': 'SMS の受信',
  'android.permission.SEND_SMS': 'SMS の送信',
  'android.permission.RECEIVE_MMS': 'MMS の受信',
  'android.permission.RECEIVE_WAP_PUSH': 'WAP プッシュの受信',
  'android.permission.READ_CALL_LOG': '通話履歴の読み取り',
  'android.permission.WRITE_CALL_LOG': '通話履歴の書き込み',
  'android.permission.PROCESS_OUTGOING_CALLS': '発信通話の処理',
  'android.permission.BIND_ACCESSIBILITY_SERVICE': 'ユーザー補助サービス',
  'android.permission.BIND_NOTIFICATION_LISTENER_SERVICE': '通知リスナーサービス',
};

export function label(value: string): string {
  return Object.prototype.hasOwnProperty.call(labels, value) ? labels[value] : value;
}

export function playProtectWarningLabel(warning: PlayProtectWarning): string {
  if (warning.type === 'target_sdk_old') {
    return `対象の Android が古い（${warning.target_sdk}。${warning.recommended} 以上を推奨）`;
  }
  if (warning.type === 'sensitive_permission') {
    return (
      'Play プロテクトに止められやすい権限：' + (warning.permissions ?? []).map(label).join('、')
    );
  }
  return warning.type;
}

export const devRegistrationValues = ['none', 'in_review', 'registered'] as const;
