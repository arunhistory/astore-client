export type UUID = string; // 小文字の UUID
export type Time = string; // RFC 3339（UTC、例 "2026-12-08T13:00:00Z"）
export type Platform = 'android' | 'windows'; // 第1段階で扱う OS
export type Hex = string; // 小文字 16 進

export interface ErrorBody {
  error: {
    code: string; // §05 0 の表
    message: string; // 日本語。そのまま画面に出してよい
    retry_after: number | null; // 秒（429/503 のとき）
    fields?: Record<string, string>; // 400 の項目別理由（キー＝入力名）
  };
}

export interface Page<T> {
  items: T[];
  next_cursor: string | null;
}

export interface Me {
  id: UUID;
  email: string;
  email_verified: boolean;
  display_name: string;
  identities: Array<'google'>;
  has_password: boolean;
  marketing_email: boolean;
  is_tester: boolean;
  status: 'active' | 'delete_pending';
  purge_at: Time | null; // delete_pending のときの消去予定
  reauth_valid_until: Time | null; // 再認証の有効期限（null は未再認証）
  consent_required: Array<LegalKind>; // 再同意が必要な規約（空なら不要）
  created_at: Time;
}

export interface SignupReq {
  email: string;
  password: string;
  display_name: string;
  consents: UUID[];
  marketing_email: boolean;
}

export interface SessionItem {
  id: UUID;
  device_label: string;
  last_seen_at: Time;
  country: string | null;
  current: boolean;
}

export type AgeRating = 'all' | '12' | '15' | '18';
export type BuildStatus = 'available' | 'halted' | 'none';

export interface AppSummary {
  slug: string;
  name: string;
  summary: string;
  icon_url: string | null;
  genre: string; // ジャンル ID
  platforms: Platform[]; // available な OS
  is_free: boolean; // 無料商品があるか
  price_from_jpy: number | null; // 最安の有料商品（第1段階は常に null）
  age_rating: AgeRating;
  updated_at: Time;
}

export interface Build {
  platform: Platform;
  status: BuildStatus;
  release_file_id: UUID | null; // available のときのみ。ダウンロード券の要求に使う
  version_name: string | null;
  size_bytes: number | null;
  sha256: Hex | null;
  min_os: string | null;
  permissions: string[]; // Android のみ。Windows は []
  updated_at: Time | null;
  channel: 'live' | 'rolling' | 'testing' | null; // 利用者に割り当てられた版の種類（表示用）
}

export interface Product {
  id: UUID;
  sku: string;
  name: string;
  kind: 'free' | 'paid_app';
  platforms: Platform[];
  price_jpy: number | null; // free は null
  owned: boolean; // 未ログインは false
}

export interface Media {
  kind: 'screenshot' | 'video';
  url: string;
  platform: Platform | null;
}

export interface ChangelogEntry {
  version_name: string;
  platform: Platform;
  body: string;
  released_at: Time;
}

export interface DataSafety {
  collects: Array<'none' | 'account_token' | 'crash_reports' | 'game_services' | 'other'>;
  collects_other: string;
  network: boolean;
  ads: boolean;
  updated_at?: Time;
}

export interface AppDetail extends AppSummary {
  data_safety?: DataSafety | null;
  release_date_text?: string | null;
  preregistration_band?: number;
  description_md: string; // Markdown。描画は許可タグのみ（見出し・段落・リスト・強調・リンク）
  media: Media[];
  builds: Build[]; // Platform ごとに 1 件（android, windows の順）
  products: Product[];
  changelog: ChangelogEntry[]; // 最新 10 件
  help_url: string | null; // アプリ別ヘルプ（/help/{slug}）があれば
  status: 'published' | 'draft' | 'coming_soon'; // draft はテスターにのみ返る
}

export type NoticeKind = 'new' | 'update' | 'sale' | 'incident' | 'maintenance' | 'important';
export interface Notice {
  id: UUID;
  kind: NoticeKind;
  title: string;
  body_md: string;
  app_slug: string | null;
  published_at: Time;
}

export type LegalKind = 'terms' | 'privacy' | 'tokushoho' | 'refund' | 'license' | 'guidelines';
export interface LegalDoc {
  document_id: UUID;
  kind: LegalKind;
  version: string;
  body_md: string;
  published_at: Time;
  requires_consent: boolean;
}

export interface LibraryItem {
  app: { slug: string; name: string; icon_url: string | null };
  products: Array<{ id: UUID; sku: string; name: string; platforms: Platform[] }>;
  builds: Build[]; // §2 の Build と同じ（release_file_id 付き）
  acquired_at: Time; // 最初の権利取得日時
}

export type TicketCategory = 'bug' | 'request' | 'report' | 'account' | 'other'; // 利用者が選べるもの（第1段階）

export interface Faq {
  slug: string;
  title: string;
  body_md: string;
  app_slug: string | null;
}

export interface TicketView {
  number: number;
  category: string;
  subject: string;
  status: 'open' | 'waiting' | 'resolved' | 'closed';
  messages: Array<{ author: 'user' | 'admin' | 'system'; body: string; created_at: Time }>;
}

export interface AdminSession {
  authenticated: boolean;
  admin: { id: UUID; email: string } | null;
  totp_fresh_until: Time | null;
}

export interface OpsMark {
  ok: boolean;
  at: Time;
}
export interface Dashboard {
  missing_data_safety?: Array<{ id: UUID; slug: string; name: string }>;
  missing_icon?: Array<{ id: UUID; slug: string; name: string }>;
  usage?: Record<'day' | 'week' | 'month', { android: number; windows: number }>;
  week?: { signups: number; acquires: number };
  needs?: { recoveries: number; appeals: number; due_soon: number };
  crashes?: { new_groups: number; reports: number };
  launcher_catalog?: { count: number; required: number };
  ops?: { restore_drill: OpsMark | null; staging: OpsMark | null };
  reviews?: { held: number; review: number; urgent: number; organized: number };
  today: { acquires: number; downloads: number; busy: number; signups: number };
  open_tickets: number;
  alerts: Array<{ level: 'warn' | 'critical'; kind: string; message: string; at: Time }>;
  releases_in_progress: Array<{
    release_id: UUID;
    app_slug: string;
    platform: Platform;
    state: ReleaseState;
    rollout_percent: number;
  }>;
}

export interface ServerStatus {
  now: {
    load1: number;
    mem_avail_mb: number;
    swap_used_mb: number;
    disk_free_pct: number;
    dl_active: number;
    dl_slots: number;
  };
  series: Array<{
    at: Time;
    load1: number;
    mem_avail_mb: number;
    disk_free_pct: number;
    dl_active: number;
    dl_busy: number;
    api_req: number;
    api_5xx: number;
  }>;
  backup: { last_success_at: Time | null; last_error: string | null };
  cert_expires_at: Time | null;
}

export type DevRegistration = 'none' | 'in_review' | 'registered';
export interface AdminApp {
  data_safety?: DataSafety | null;
  release_date_text?: string | null;
  dev_registration?: DevRegistration;
  is_store?: boolean; // ストア自身。管理APIでのみ表示する読み取り専用値
  id: UUID;
  slug: string;
  name: string;
  summary: string;
  description_md: string;
  genre: string;
  age_rating: AgeRating;
  status: 'draft' | 'published' | 'hidden' | 'coming_soon';
  icon_url: string | null;
  github_repo: string | null;
  auto_import: boolean;
  android_package: string | null;
  featured_rank: number | null;
  signing_certs: Array<{ platform: Platform; cert_sha256: Hex; note: string | null }>;
  media: Array<Media & { id: UUID; sort_order: number }>;
  min_supported: Partial<Record<Platform, number>>; // 最低対応 version_code（SDK のバージョン確認用）
  created_at: Time;
  updated_at: Time;
}
export type AdminAppInput = Partial<
  Omit<
    AdminApp,
    'is_store' | 'id' | 'signing_certs' | 'media' | 'icon_url' | 'created_at' | 'updated_at'
  >
>;

export type ReleaseState =
  | 'imported'
  | 'verified'
  | 'rejected'
  | 'testing'
  | 'rolling'
  | 'live'
  | 'halted'
  | 'superseded';

export interface ImportJob {
  id: UUID;
  app_id: UUID;
  source: 'github' | 'upload' | 'restore';
  github_tag: string | null;
  status: 'queued' | 'running' | 'failed' | 'done';
  step: string | null;
  error: string | null;
  release_ids: UUID[];
  created_at: Time;
  finished_at: Time | null;
}

export interface PlayProtectWarning {
  type: string;
  target_sdk?: number;
  recommended?: number;
  permissions?: string[];
}
export interface AdminRelease {
  target_sdk?: number | null;
  play_protect_warnings?: PlayProtectWarning[];
  id: UUID;
  app_id: UUID;
  platform: Platform;
  version_name: string;
  version_code: number;
  github_tag: string | null;
  state: ReleaseState;
  rollout_percent: number; // rolling のとき 5|20、live は 100、それ以外 0
  rollout_paused: boolean;
  rollout_next_at: Time | null; // 次に自動で広がる時刻（paused 中・rolling 以外は null）
  reject_reason: string | null;
  changelog: string;
  files: Array<{
    id: UUID;
    filename: string;
    size_bytes: number;
    sha256: Hex;
    status: 'present' | 'deleted' | 'quarantined';
  }>;
  files_delete_at: Time | null;
  import_job: {
    status: 'queued' | 'running' | 'failed' | 'done';
    step: string | null;
    error: string | null;
  } | null;
  created_at: Time;
  live_at: Time | null;
  actions: ReleaseAction[]; // サーバーが「今押せる操作」を返す。画面はこれだけを表示する
}
export type ReleaseAction =
  | 'start_testing'
  | 'approve'
  | 'pause'
  | 'resume'
  | 'halt'
  | 'rollback'
  | 'complete';

export interface RollbackCandidate {
  // 戻し先
  release_id: UUID;
  version_name: string;
  file_present: boolean; // true: 即時に戻る ／ false: GitHub から取り込み直し後に承認で戻る
}

export interface AdminUserSummary {
  id: UUID;
  email: string;
  display_name: string;
  status: string;
  created_at: Time;
}
export interface AdminUser extends AdminUserSummary {
  age_band: string;
  email_verified: boolean;
  is_tester: boolean;
  identities: string[];
  locked_until: Time | null;
  download_suspended_until: Time | null;
  delete_requested_at: Time | null;
  entitlements: Array<{
    id: UUID;
    product: { id: UUID; sku: string; name: string };
    source: string;
    status: 'active' | 'revoked';
    revoke_reason: string | null;
    granted_at: Time;
    revoked_at: Time | null;
  }>;
  sessions: Array<{ id: UUID; device_label: string; last_seen_at: Time }>;
  recent_security_events: SecurityEvent[]; // 最新 20 件
  review_standing?: number;
  report_trust?: number;
  review_standing_events?: PointEvent[];
  report_trust_events?: PointEvent[];
  suspend_reason?: string | null;
  suspend_note?: string | null;
  family?: { parents: FamilyMember[]; children: FamilyMember[] };
  player_xp?: number;
  player_level?: number;
  secret_question_registered?: boolean;
  billing_registered?: boolean;
  last_used_at?: Time | null;
  dormant_delete_on?: string | null;
  dormant_notices_sent?: number;
  // 運営が作ったアカウントだけ（本人が登録したものは null）
  // 運営用アカウント（自社アプリの制限と広告を外す）
  is_staff?: boolean;
  // 運営のドメインのメールか（運営用にできるのはこれだけ）
  own_domain?: boolean;
  initial_password?: { state: InitialState; expires_at: Time | null } | null;
}
export type InitialState = 'not_issued' | 'issued' | 'expired' | 'locked' | 'done';
// 初回パスワードの原文は、この応答にしか入らない。
export interface InitialIssued {
  user: AdminUser;
  initial_password: string;
  expires_at: Time;
}
export interface FamilyMember {
  id: UUID;
  display_name: string;
}
export interface PointEvent {
  delta: number;
  reason: string;
  at?: Time;
  created_at?: Time;
}
export interface AccountRecovery {
  id: UUID;
  kind: string;
  status: 'pending' | 'approved' | 'rejected' | 'cancelled' | 'done' | 'expired';
  user_id: UUID | null;
  new_email: string | null;
  checks: {
    birth_date: boolean;
    answer: boolean | null;
    signup_month: boolean;
    apps_given: number;
    apps_matched: number;
    device: boolean | null;
  };
  approvable: boolean;
  ticket_id: UUID | null;
  ip: string | null;
  created_at: Time;
  decided_at: Time | null;
  execute_after: Time | null;
}
export interface DormantUser {
  id: UUID;
  display_name: string;
  last_used_at: Time | null;
  dormant_delete_on: string | null;
  flags: { family: boolean; suspended: boolean; open_case: boolean };
}

export interface AdminTicketSummary {
  id: UUID;
  number: number;
  category: string;
  priority: 'low' | 'normal' | 'high';
  status: 'open' | 'waiting' | 'resolved' | 'closed';
  subject: string;
  email: string;
  app_slug: string | null;
  updated_at: Time;
}
export interface AdminTicket extends AdminTicketSummary {
  user_id: UUID | null;
  messages: Array<{
    id: number;
    author: 'user' | 'admin' | 'system';
    body: string;
    created_at: Time;
  }>;
}

export interface AdminNotice extends Notice {
  platforms: Platform[] | null;
  owners_only: boolean;
  app_id: UUID | null;
  publish_at: Time;
}

export interface SecurityEvent {
  id: number;
  at: Time;
  kind: string;
  severity: 'info' | 'warn' | 'high' | 'critical';
  user_id: UUID | null;
  ip: string | null;
  detail: Record<string, unknown>;
  action: string | null; // 自動処置（例 'download_suspend_24h'）
  handled_at: Time | null;
  handled_note: string | null;
}

export interface AuditLog {
  id: number;
  at: Time;
  actor_type: string;
  actor_id: string | null;
  action: string;
  target_type: string | null;
  target_id: string | null;
  detail: Record<string, unknown>;
}
