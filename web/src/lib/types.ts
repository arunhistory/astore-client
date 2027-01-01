export type UUID = string; // 小文字の UUID
export type Time = string; // RFC 3339（UTC、例 "2026-12-08T13:00:00Z"）
export type Platform = 'android' | 'windows'; // 第1段階で扱う OS
export type Hex = string; // 小文字 16 進

export interface ErrorBody {
  error: {
    code: string; // §05 0 の表
    message: string; // 日本語。そのまま画面に出してよい
    retry_after: number | null; // 秒（429/503 のとき）
    remaining_attempts?: number;
    fields?: Record<string, string>; // 400 の項目別理由（キー＝入力名）
  };
}

export interface Page<T> {
  items: T[];
  next_cursor: string | null;
}

export type Gender = 'male' | 'female' | 'other' | 'none';
export interface ProfileInput {
  birth_date: string;
  gender: Gender | '';
  guardian_consent: boolean;
}
export interface ChallengeReply {
  challenge_id: string;
  purpose: 'new_device' | 'sensitive' | 'totp' | 'initial_password';
  method?: 'email' | 'totp';
}

export interface Me {
  birth_date: string | null;
  gender: Gender | null;
  profile_required: boolean;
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
  pending_email: string | null;
  consent_required: Array<LegalKind>; // 再同意が必要な規約（空なら不要）
  created_at: Time;
}

export interface SignupReq extends ProfileInput {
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
  trusted: boolean;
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

export type Arch = 'universal' | 'x64';

export interface BuildFile {
  release_file_id: UUID;
  arch: Arch;
  size_bytes: number;
  sha256: Hex;
  version_code: number | null;
  signer_sha256: Hex | null;
}

export interface Build {
  platform: Platform;
  status: BuildStatus;
  files: BuildFile[];
  release_file_id: UUID | null; // 互換用：files[0].release_file_id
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
  android_package: string | null;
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

export interface DownloadTicket {
  url: string;
  expires_at: Time;
  sha256: Hex;
  size_bytes: number;
  filename: string;
}
