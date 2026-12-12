// 管理画面の表示専用。APIへ送る値は変更しない。
const labels: Readonly<Record<string, string>> = {
  draft: '下書き',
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
};

export function label(value: string): string {
  return Object.prototype.hasOwnProperty.call(labels, value) ? labels[value] : value;
}
