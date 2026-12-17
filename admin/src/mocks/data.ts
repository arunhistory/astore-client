import type {
  AdminApp,
  AdminRelease,
  ImportJob,
  AdminUser,
  AdminTicket,
  AdminNotice,
  LegalDoc,
  SecurityEvent,
  AuditLog,
  AdminSession,
  Faq,
  Platform,
  ReleaseAction,
} from '../lib/types';

export const id = (n: number) => '00000000-0000-4000-8000-' + String(n).padStart(12, '0');
export const now = () => new Date().toISOString();
export const future = (ms: number) => new Date(Date.now() + ms).toISOString();
export const appId = id(1);
export const releaseId = id(2);
export const previousId = id(3);
export const userId = id(4);
export const ticketId = id(5);
export const productId = id(6);
export const anonymous: AdminSession = {
  authenticated: false,
  admin: null,
  totp_fresh_until: null,
};
export const demoApp: AdminApp = {
  is_store: false,
  id: appId,
  slug: 'kingdom30',
  name: '30日王国',
  summary: 'ダミーアプリ',
  description_md: '開発用',
  genre: 'game',
  age_rating: 'all',
  status: 'published',
  dev_registration: 'none',
  icon_url: null,
  github_repo: null,
  auto_import: false,
  android_package: null,
  featured_rank: null,
  signing_certs: [],
  media: [],
  min_supported: {},
  created_at: now(),
  updated_at: now(),
};
export function allowedActions(r: AdminRelease): ReleaseAction[] {
  switch (r.state) {
    case 'verified':
      return ['start_testing', 'approve'];
    case 'testing':
      return ['approve'];
    case 'rolling':
      return [r.rollout_paused ? 'resume' : 'pause', 'halt', 'complete'];
    case 'live':
      return ['halt'];
    case 'superseded':
      return r.import_job?.status === 'done' && r.files.every((f) => f.status === 'present')
        ? ['approve']
        : [];
    default:
      return [];
  }
}
export function newRelease(
  app_id: string,
  platform: Platform,
  version_name: string,
  version_code: number,
): AdminRelease {
  return {
    id: crypto.randomUUID(),
    app_id,
    platform,
    version_name,
    version_code,
    github_tag: null,
    target_sdk: null,
    play_protect_warnings: [],
    state: 'imported',
    rollout_percent: 0,
    rollout_paused: false,
    rollout_next_at: null,
    reject_reason: null,
    changelog: '',
    files: [],
    files_delete_at: null,
    import_job: { status: 'queued', step: null, error: null },
    created_at: now(),
    live_at: null,
    actions: [],
  };
}
const file = {
  id: id(20),
  filename: 'mock.apk',
  size_bytes: 12,
  sha256: '0'.repeat(64),
  status: 'present' as const,
};
const current: AdminRelease = {
  ...newRelease(appId, 'android', '2.0.0', 2),
  id: releaseId,
  state: 'testing',
  github_tag: 'v2.0.0',
  target_sdk: 34,
  play_protect_warnings: [{ type: 'target_sdk_old', target_sdk: 34, recommended: 35 }],
  files: [file],
  import_job: null,
  actions: ['approve'],
};
const previous: AdminRelease = {
  ...newRelease(appId, 'android', '1.0.0', 1),
  id: previousId,
  state: 'superseded',
  github_tag: 'v1.0.0',
  files: [{ ...file, id: id(21), status: 'deleted' }],
  import_job: null,
  live_at: now(),
  actions: [],
};
const event: SecurityEvent = {
  id: 1,
  at: now(),
  kind: 'download_ips',
  severity: 'high',
  user_id: userId,
  ip: null,
  detail: { count: 11 },
  action: 'download_suspend_24h',
  handled_at: null,
  handled_note: null,
};
const user: AdminUser = {
  id: userId,
  email: 'user@example.test',
  display_name: '模擬利用者',
  status: 'active',
  created_at: now(),
  age_band: '25_34',
  email_verified: true,
  is_tester: false,
  identities: [],
  locked_until: null,
  download_suspended_until: future(86400000),
  delete_requested_at: null,
  entitlements: [
    {
      id: id(22),
      product: { id: productId, sku: 'mock-free', name: '30日王国' },
      source: 'free',
      status: 'active',
      revoke_reason: null,
      granted_at: now(),
      revoked_at: null,
    },
  ],
  sessions: [{ id: id(23), device_label: '模擬端末', last_seen_at: now(), ip: null }],
  recent_security_events: [event],
};
const ticket: AdminTicket = {
  id: ticketId,
  number: 1,
  category: 'bug',
  priority: 'normal',
  status: 'open',
  subject: '起動しない',
  email: user.email,
  app_slug: demoApp.slug,
  updated_at: now(),
  user_id: userId,
  messages: [{ id: 1, author: 'user', body: '起動できません', created_at: now() }],
};
export type GuardRule = {
  kind: string;
  window_sec: number;
  threshold: number;
  action: string;
  action_sec: number;
  enabled: boolean;
};
export type KnownIssue = {
  id: string;
  app_id: string | null;
  keywords: string[];
  reply: string;
  active: boolean;
};
export type SupportRule = {
  id?: string;
  sort_order: number;
  keywords: string[];
  category: string;
  priority: string;
  faq_slug: string | null;
  auto_reply: boolean;
};
export type AdminFaq = Faq & { sort_order: number };
export type MockImport = {
  job: ImportJob;
  platform: Platform;
  version: string;
  changelog: string;
  filename: string;
  failure: string | null;
};

export type State = {
  github?: import('../lib/github').GitHubStatus;
  adminDevices?: import('../lib/adminDevices').AdminDevice[];
  session: AdminSession;
  apps: AdminApp[];
  releases: AdminRelease[];
  imports: MockImport[];
  noticeEmails: { notice_id: string; priority: 'high' | 'low' }[];
  users: AdminUser[];
  tickets: AdminTicket[];
  notices: AdminNotice[];
  legal: (LegalDoc & { consent_count: number })[];
  events: SecurityEvent[];
  audit: AuditLog[];
  faqs: AdminFaq[];
  knownIssues: KnownIssue[];
  supportRules: SupportRule[];
  guardRules: GuardRule[];
  lastActivity: number;
};
function initial(): State {
  return {
    session: anonymous,
    apps: [demoApp],
    releases: [current, previous],
    imports: [],
    noticeEmails: [],
    users: [user],
    tickets: [ticket],
    notices: [],
    legal: [],
    events: [event],
    audit: [],
    faqs: [],
    knownIssues: [],
    supportRules: [],
    guardRules: [
      {
        kind: 'download_ips',
        window_sec: 86400,
        threshold: 10,
        action: 'download_suspend_24h',
        action_sec: 86400,
        enabled: true,
      },
    ],
    lastActivity: Date.now(),
  };
}
const key = 'astore-development-admin';
export function read(): State {
  const value = sessionStorage.getItem(key);
  const state = value ? (JSON.parse(value) as State) : structuredClone(initial());
  state.imports ??= [];
  state.noticeEmails ??= [];
  return state;
}
export function save(state: State) {
  sessionStorage.setItem(key, JSON.stringify(state));
}
export function audit(state: State, action: string, target_id: string | null) {
  state.audit.push({
    id: state.audit.length + 1,
    at: now(),
    actor_type: 'admin',
    actor_id: state.session.admin?.id ?? null,
    action,
    target_type: null,
    target_id,
    detail: {},
  });
}
