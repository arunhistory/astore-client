import type {
  AppDetail,
  AppSummary,
  Faq,
  LegalDoc,
  Me,
  Notice,
  Platform,
  TicketView,
} from '../lib/types';

export const id = (n: number) => '00000000-0000-4000-8000-' + String(n).padStart(12, '0');
export const now = () => new Date().toISOString();
export const time = (ms: number) => new Date(Date.now() + ms).toISOString();
export const productId = id(1);
export const fileIds = { android: id(2), windows: id(3) };
export const dummyText = 'A Store mock file only\n';
export const dummyFile = new TextEncoder().encode(dummyText);
export async function sha256(value: string) {
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return Array.from(new Uint8Array(bytes), (b) => b.toString(16).padStart(2, '0')).join('');
}
export const demo: AppSummary = {
  slug: 'kingdom30',
  name: '30日王国',
  summary: 'テスト用アプリ情報',
  icon_url: null,
  genre: 'game',
  platforms: ['android', 'windows'],
  price_from_jpy: null,
  is_free: true,
  age_rating: 'all',
  updated_at: '2026-01-01T00:00:00Z',
};
export async function detail(owned: boolean): Promise<AppDetail> {
  const hash = await sha256(dummyText);
  return {
    ...demo,
    description_md: '## 30日王国\n開発用の模擬情報です。',
    media: [{ kind: 'screenshot', url: '/mock-image.svg', platform: null }],
    builds: (['android', 'windows'] as Platform[]).map((platform) => ({
      platform,
      status: 'available',
      release_file_id: fileIds[platform],
      version_name: '0.0.0',
      size_bytes: dummyFile.length,
      sha256: hash,
      min_os: platform === 'android' ? 'Android 13' : 'Windows 10',
      permissions: [],
      updated_at: demo.updated_at,
      channel: 'live',
    })),
    products: [
      {
        id: productId,
        sku: 'mock-free',
        name: demo.name,
        kind: 'free',
        platforms: demo.platforms,
        price_jpy: null,
        owned,
      },
    ],
    changelog: [
      { platform: 'android', version_name: '0.0.0', body: '模擬版', released_at: demo.updated_at },
    ],
    help_url: '/help/login',
    status: 'published',
  };
}
export const legal: LegalDoc[] = (
  ['terms', 'privacy', 'tokushoho', 'refund', 'license'] as const
).map((kind, i) => ({
  document_id: id(10 + i),
  kind,
  version: 'mock',
  body_md: '開発用のダミー文書です。',
  published_at: demo.updated_at,
  requires_consent: i < 2,
}));
export const faq: Faq = {
  slug: 'login',
  title: 'ログインできない場合',
  body_md: 'メールアドレスを確認してください。',
  app_slug: null,
};
export const notices: Notice[] = [
  {
    id: id(20),
    kind: 'new',
    title: '30日王国の模擬公開',
    body_md: '開発用のお知らせです。',
    app_slug: demo.slug,
    published_at: demo.updated_at,
  },
];
export function newUser(email: string, display_name: string): Me {
  return {
    id: id(30),
    email,
    display_name,
    email_verified: false,
    identities: [],
    has_password: true,
    marketing_email: false,
    is_tester: false,
    status: 'active',
    purge_at: null,
    reauth_valid_until: null,
    consent_required: [],
    created_at: now(),
  };
}
type Ticket = { view: TicketView; owner: string | null; key: string };
type State = {
  user: Me;
  passwordHash: string;
  logged: boolean;
  owned: boolean;
  acquiredAt: string | null;
  verifiedTokenUsed: boolean;
  resetTokenUsed: boolean;
  resendAt: number;
  busyOnce: boolean;
  tickets: Ticket[];
  downloads: Record<string, { expires: number; platform: Platform }>;
};
const storageKey = 'astore-development-web';
export async function readState(): Promise<State> {
  const saved = sessionStorage.getItem(storageKey);
  if (saved) return JSON.parse(saved) as State;
  const state: State = {
    user: { ...newUser('library@example.test', 'ライブラリ試験'), email_verified: true },
    passwordHash: await sha256('fixture-only-pass'),
    logged: false,
    owned: true,
    acquiredAt: now(),
    verifiedTokenUsed: false,
    resetTokenUsed: false,
    resendAt: 0,
    busyOnce: false,
    tickets: [],
    downloads: {},
  };
  save(state);
  return state;
}
export function save(state: State) {
  sessionStorage.setItem(storageKey, JSON.stringify(state));
}
export function token() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}
