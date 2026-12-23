// 21 の管理画面（A17〜A22）で使う型と、画面に依存しない判定。

export type ReviewTab = 'held' | 'review' | 'all';
export const reviewTabs: { id: ReviewTab; label: string }[] = [
  { id: 'held', label: '非公開' },
  { id: 'review', label: '要確認' },
  { id: 'all', label: 'すべて' },
];
export interface AdminReview {
  id: string;
  app_id: string;
  app_name: string;
  user_id: string;
  author_name: string;
  rating: number;
  body: string;
  version_name: string | null;
  status: 'published' | 'held' | 'hidden';
  held_reason: string | null;
  hidden_reason: string | null;
  created_at: string;
  helpful_count: number;
  risk_score: number;
  risk_level: number;
  reply: string | null;
  findings: string[];
  reports: { reason: string; count: number }[] | null;
}
export const hideReasons = [
  { id: 'spam', label: '宣伝・スパム' },
  { id: 'offensive', label: '攻撃的・不快' },
  { id: 'personal_info', label: '個人情報' },
  { id: 'unrelated', label: '製品と関係ない' },
  { id: 'other', label: 'その他' },
] as const;
export type HideReason = (typeof hideReasons)[number]['id'];
export const findingLabels: Record<string, string> = {
  light: 'NG ワード（軽い）',
  heavy: 'NG ワード（重い）',
  personal_info: '個人情報らしいもの',
};

/** タブを切り替えたときの一覧の問い合わせ（A17）。 */
export function reviewQuery(tab: ReviewTab, appId = '', cursor = '') {
  const q = new URLSearchParams({ tab });
  if (appId) q.set('app_id', appId);
  if (cursor) q.set('cursor', cursor);
  return '/admin/v1/reviews?' + q.toString();
}

/** 非表示は理由が必須。「その他」は自由記述も必須（A17）。 */
export function canHide(reason: string, note: string) {
  if (!hideReasons.some((r) => r.id === reason)) return false;
  return reason !== 'other' || note.trim().length > 0;
}

export interface NgWord {
  word: string;
  severity: 'light' | 'heavy';
}
export const NG_WORD_LIMIT = 500;
/** NG ワードは 1〜40 文字、500 語まで（A18）。 */
export function ngWordProblem(word: string, list: NgWord[]) {
  const value = word.trim();
  const length = Array.from(value).length;
  if (length < 1 || length > 40) return '1〜40 文字で入力してください';
  if (list.some((w) => w.word === value)) return 'すでに登録されています';
  if (list.length >= NG_WORD_LIMIT) return '500 語まで登録できます';
  return '';
}

export interface Achievement {
  id: string;
  key: string;
  name: string;
  description: string;
  points: number;
  hidden: boolean;
  sort: number;
  unlocked_count: number;
}
export interface Leaderboard {
  id: string;
  key: string;
  name: string;
  sort_order: 'desc' | 'asc';
  min_score: number;
  max_score: number;
  format: 'number' | 'time_ms';
  score_count: number;
}
export interface LeaderboardEntry {
  user_id: string;
  display_name: string;
  score: number;
  status: string;
  submitted_at: string;
}
/** key は作ったら変えられない。ランキングは並べ方も変えられない（A19）。 */
export function editableGameFields(kind: 'achievement' | 'leaderboard', editing: boolean) {
  const all =
    kind === 'achievement'
      ? ['key', 'name', 'description', 'points', 'hidden']
      : ['key', 'name', 'sort_order', 'min_score', 'max_score', 'format'];
  if (!editing) return all;
  return all.filter((f) => f !== 'key' && f !== 'sort_order');
}
export const KEY_PATTERN = /^[a-z0-9_]{1,40}$/;

export interface CrashGroup {
  fingerprint: string;
  app_id: string;
  app_name: string;
  first_seen: string;
  last_seen: string;
  count: number;
  count_7d: number;
  status: 'open' | 'closed';
  sample_message: string;
  sample_stack?: string;
}

export interface CatalogItem {
  id: string;
  name: string;
  genre: string;
  version: string;
}
export interface LauncherCatalog {
  count: number;
  required: number;
  remaining: number;
  items: CatalogItem[];
  genres: Record<string, number>;
}
/** A21 の見出し：「あと n 本」か「申請できます」。 */
export function catalogStatus(count: number, required = 20) {
  return count >= required ? '申請できます' : 'あと ' + (required - count) + ' 本';
}
/** store_url は Microsoft Store の製品ページだけ（20 §3.8）。 */
export function validStoreUrl(value: string) {
  if (value === '') return true;
  try {
    const u = new URL(value);
    return u.protocol === 'https:' && u.hostname === 'apps.microsoft.com' && u.username === '';
  } catch {
    return false;
  }
}

/** A15 の区画の対象。windows（ランチャー）を足した。 */
export const sectionPlatforms = [
  { id: 'all', label: 'すべて' },
  { id: 'android', label: 'Android' },
  { id: 'pc', label: 'PC（Web）' },
  { id: 'windows', label: 'Windows（ランチャー）' },
] as const;

export interface OpsRecord {
  id: number;
  kind: string;
  ok: boolean;
  detail: string;
  recorded_by: string;
  created_at: string;
}
// サーバーの ops_records の種類（21 §13・§15）と同じ。
export const opsKinds = [
  { id: 'restore_drill', label: '復元の練習' },
  { id: 'backup_decrypt_check', label: 'バックアップの復号の確認' },
  { id: 'os_update', label: 'OS の更新' },
  { id: 'reboot', label: '再起動' },
  { id: 'logrotate_fix', label: 'ログの権限の直し' },
  { id: 'stg_deploy', label: '試験用の環境への反映' },
] as const;
/** 運営の点検の手入力は TOTP の確認が要る操作（A22）。 */
export const totpOperations = new Set([
  'review.hide',
  'review.restore',
  'ng_word.delete',
  'leaderboard.score_delete',
  'ops.record',
  'order.refund',
  'order.chargeback',
  'wallet.adjust',
]);
export function needsTotp(operation: string) {
  return totpOperations.has(operation);
}
export function opsRecordValid(kind: string, detail: string, ok: boolean | null) {
  return opsKinds.some((k) => k.id === kind) && ok !== null && detail.trim().length > 0;
}
