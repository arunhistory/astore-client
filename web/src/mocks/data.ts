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
export const dummyText = 'PenACE.oc mock file only\n';
export const dummyFile = new TextEncoder().encode(dummyText);
export async function sha256(value: string) {
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(value));
  return Array.from(new Uint8Array(bytes), (b) => b.toString(16).padStart(2, '0')).join('');
}
// 表示用の架空のカタログ。実際の配信・版番号を示すものではない。
const entries = [
  [
    'kingdom30',
    '30日王国',
    '30日間で王国を発展させる育成シミュレーション。',
    'game',
    ['android', 'windows'],
    '1.1.2',
    87000000,
    158000000,
    '#315e84',
    '資源を集め、施設を建て、仲間と王国の発展を目指そう。',
  ],
  [
    'mickshoi',
    'ミックしょい！',
    '定番からオリジナルまで楽しめるテーブルゲーム集。',
    'game',
    ['android', 'windows'],
    '1.2.0',
    124000000,
    210000000,
    '#6745a2',
    'トランプやボードゲームを一人でも友達とも遊べます。',
  ],
  [
    'wanwan-everyday',
    'わんわんエブリデイ',
    '毎日のお世話で愛犬との暮らしを楽しもう。',
    'game',
    ['android'],
    '1.0.1',
    96000000,
    0,
    '#bd7341',
    'ごはんや散歩を通じて、個性豊かなわんこと仲良くなれます。',
  ],
  [
    'schedule-chan',
    'スケジュールちゃん',
    '予定と日々のタスクをまとめて管理。',
    'productivity',
    ['android'],
    '1.3.0',
    28000000,
    0,
    '#347c70',
    '予定を整理し、今日やるべきことを手軽に確認できます。',
  ],
  [
    'utamita-a',
    'うたみたA',
    '歌声の録音と編集をスマートフォンで。',
    'music',
    ['android'],
    '1.0.2',
    74000000,
    0,
    '#a74676',
    '録音した歌声を編集し、音量やエフェクトを調整できます。',
  ],
  [
    'afile',
    'アファイル',
    'ファイル整理とメディア管理をひとつに。',
    'tool',
    ['android'],
    '1.0.3',
    42000000,
    0,
    '#4268b4',
    '端末内のファイルを検索し、種類別に整理できます。',
  ],
] as const;
export const genres = [
  { id: 'game', name: 'ゲーム' },
  { id: 'tool', name: 'ツール' },
  { id: 'productivity', name: '仕事効率化' },
  { id: 'education', name: '教育' },
  { id: 'entertainment', name: 'エンタメ' },
  { id: 'music', name: '音楽' },
  { id: 'lifestyle', name: 'ライフスタイル' },
  { id: 'health', name: '健康' },
  { id: 'finance', name: 'お金' },
  { id: 'other', name: 'その他' },
];
export const apps: AppSummary[] = entries.map((row, index) => ({
  slug: row[0],
  name: row[1],
  summary: row[2],
  icon_url: null,
  genre: row[3],
  platforms: [...row[4]],
  price_from_jpy: null,
  is_free: true,
  age_rating: 'all',
  updated_at: new Date(Date.UTC(2026, 11, 8 - index, 2)).toISOString(),
}));
export const demo = apps[0];
export function productFor(index: number) {
  return index === 0 ? productId : id(100 + index * 10);
}
export function fileFor(index: number, platform: Platform) {
  return index === 0 ? fileIds[platform] : id(101 + index * 10 + Number(platform === 'windows'));
}
export function ownedAt(state: State, index: number) {
  return index === 0
    ? state.owned
      ? (state.acquiredAt ?? now())
      : null
    : (state.extraOwned?.[productFor(index)] ?? null);
}
export async function detail(owned: boolean, index = 0): Promise<AppDetail> {
  const app = apps[index];
  const row = entries[index];
  const hash = await sha256(dummyText);
  return {
    ...app,
    android_package: 'com.arunhistory.' + app.slug.replaceAll('-', ''),
    description_md: row[9] + '\n\n' + app.summary,
    media: [1, 2, 3].map((index) => ({
      kind: 'screenshot' as const,
      url: '/mock/' + app.slug + '-' + index + '.svg',
      platform: null,
    })),
    builds: (['android', 'windows'] as Platform[]).map((platform) => {
      const available = app.platforms.includes(platform);
      return {
        platform,
        status: available ? 'available' : 'none',
        files: available
          ? [
              {
                release_file_id: fileFor(index, platform),
                arch: platform === 'windows' ? 'x64' : 'universal',
                size_bytes: row[platform === 'android' ? 6 : 7],
                sha256: hash,
                version_code: platform === 'android' ? 1 : null,
                signer_sha256: platform === 'android' ? '0'.repeat(64) : null,
              },
            ]
          : [],
        release_file_id: available ? fileFor(index, platform) : null,
        version_name: available ? row[5] : null,
        size_bytes: available ? row[platform === 'android' ? 6 : 7] : null,
        sha256: available ? hash : null,
        min_os: available
          ? platform === 'android'
            ? 'Android 13'
            : 'Windows 10／11（64 ビット）'
          : null,
        permissions: [],
        updated_at: available ? app.updated_at : null,
        channel: available ? 'live' : null,
      };
    }),
    products: [
      {
        id: productFor(index),
        sku: app.slug + '-free',
        name: app.name,
        kind: 'free',
        platforms: app.platforms,
        price_jpy: null,
        owned,
      },
    ],
    changelog: app.platforms.map((platform) => ({
      platform,
      version_name: row[5],
      body: '操作性の改善と軽微な不具合の修正。',
      released_at: app.updated_at,
    })),
    help_url: '/help/login',
    status: 'published',
  };
}
export const legal: LegalDoc[] = (
  ['terms', 'privacy', 'tokushoho', 'refund', 'license', 'guidelines'] as const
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
    birth_date: '1990-01-01',
    gender: 'none',
    profile_required: false,
    identities: [],
    has_password: true,
    marketing_email: false,
    is_tester: false,
    status: 'active',
    purge_at: null,
    reauth_valid_until: null,
    pending_email: null,
    consent_required: [],
    created_at: now(),
  };
}
type Ticket = { view: TicketView; owner: string | null; key: string };
type State = {
  user: Me;
  passwordHash: string;
  logged: boolean;
  deviceTrusted?: boolean;
  challenge?: {
    id: string;
    purpose: 'new_device' | 'sensitive';
    attempts: number;
    expires: number;
  };
  owned: boolean;
  acquiredAt: string | null;
  extraOwned?: Record<string, string>;
  verifiedTokenUsed: boolean;
  resetTokenUsed: boolean;
  resendAt: number;
  resendQuotaUntil?: number;
  storeDownloads?: number[];
  googlePending?: { email: string; name: string; expires_at: string };
  emailChange?: { expires_at: string; used: boolean };
  busyOnce: boolean;
  tickets: Ticket[];
  downloads: Record<string, { expires: number; platform: Platform }>;
};
const storageKey = 'astore-development-web';
export async function readState(): Promise<State> {
  const saved = sessionStorage.getItem(storageKey);
  if (saved) {
    const state = JSON.parse(saved) as State;
    state.user.pending_email ??= null;
    state.user.birth_date ??= state.user.profile_required ? null : '1990-01-01';
    state.user.gender ??= state.user.profile_required ? null : 'none';
    state.user.profile_required ??= false;
    return state;
  }
  const state: State = {
    user: {
      ...newUser('library@example.test', 'ライブラリ試験'),
      email_verified: sessionStorage.getItem('astore-preview-ip-mode') !== 'true',
    },
    passwordHash: await sha256('fixture-only-pass'),
    logged: false,
    deviceTrusted: sessionStorage.getItem('wp18-new-device') !== 'true',
    owned: true,
    acquiredAt: now(),
    verifiedTokenUsed: false,
    resetTokenUsed: false,
    resendAt: 0,
    busyOnce: false,
    tickets: [],
    downloads: {},
  };
  if (sessionStorage.getItem('wp18-profile-required') === 'true') {
    state.user.birth_date = null;
    state.user.gender = null;
    state.user.profile_required = true;
  }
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
