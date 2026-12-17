export const launchItems = ['fincode_review', 'tokushoho_switched', 'terms_published'] as const;
export type LaunchItem = (typeof launchItems)[number];

export interface LaunchCheck {
  item: LaunchItem;
  checked: boolean;
  checked_by: string | null;
  checked_at: string | null;
  note: string;
}

export const launchLabels: Record<LaunchItem, string> = {
  fincode_review: 'fincode 本番審査が完了',
  tokushoho_switched: '特商法の表記を住所・050番号へ切替済み',
  terms_published: '課金に関する規約を公開済み',
};

export function checksComplete(items: LaunchCheck[]) {
  return launchItems.every((id) => items.some((row) => row.item === id && row.checked));
}

export function canSaveCheck(note: string, checked: boolean, paymentsEnabled: boolean) {
  return note.trim().length > 0 && Array.from(note).length <= 200 && (!paymentsEnabled || checked);
}
