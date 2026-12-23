import { HttpResponse } from 'msw';
import { endpoint, invalid, missing, paged } from './http';
import type {
  Achievement,
  AdminReview,
  CrashGroup,
  Leaderboard,
  NgWord,
  OpsRecord,
} from '../lib/wp30';

// 21 の A17〜A22 の模型（画面の確認と Playwright 用。サーバーの形に合わせる）。
const now = () => new Date().toISOString();
let reviews: AdminReview[] = [
  {
    id: 'rv-held',
    app_id: 'demo',
    app_name: '30日王国',
    user_id: 'u-demo',
    author_name: 'たろう',
    rating: 1,
    body: '連絡はこちらへ［省略］',
    version_name: '3.0.0',
    status: 'held',
    held_reason: 'personal_info',
    hidden_reason: null,
    created_at: now(),
    helpful_count: 0,
    risk_score: 6,
    risk_level: 4,
    reply: null,
    findings: ['personal_info'],
    reports: [{ reason: 'personal_info', count: 1 }],
  },
  {
    id: 'rv-review',
    app_id: 'demo',
    app_name: '30日王国',
    user_id: 'u-two',
    author_name: 'はなこ',
    rating: 2,
    body: 'ちょっとむずかしい',
    version_name: '3.0.0',
    status: 'published',
    held_reason: null,
    hidden_reason: null,
    created_at: now(),
    helpful_count: 3,
    risk_score: 2.5,
    risk_level: 2,
    reply: null,
    findings: [],
    reports: [{ reason: 'offensive', count: 2 }],
  },
];
let words: NgWord[] = [{ word: 'ばか', severity: 'light' }];
let achievements: Achievement[] = [
  {
    id: 'ach-1',
    key: 'first_win',
    name: 'はじめての勝利',
    description: '1 回勝つ',
    points: 10,
    hidden: false,
    sort: 0,
    unlocked_count: 4,
  },
];
let boards: Leaderboard[] = [
  {
    id: 'lb-1',
    key: 'high_score',
    name: 'ハイスコア',
    sort_order: 'desc',
    min_score: 0,
    max_score: 999999,
    format: 'number',
    score_count: 1,
  },
];
const crashes: CrashGroup[] = [
  {
    fingerprint: 'a1b2c3d4',
    app_id: 'demo',
    app_name: '30日王国',
    first_seen: now(),
    last_seen: now(),
    count: 12,
    count_7d: 5,
    status: 'open',
    sample_message: 'NullPointerException',
    sample_stack: 'at kingdom.Main.start(Main.kt:10)',
  },
];
const ops: OpsRecord[] = [];

const tab = (r: AdminReview, t: string | null) =>
  t === 'all'
    ? true
    : t === 'review'
      ? r.risk_level === 2 || r.risk_level === 3
      : r.status === 'held';

export const wp30Handlers = [
  endpoint('get', '/reviews', (_s, { request }) => {
    const t = new URL(request.url).searchParams.get('tab');
    const items = reviews.filter((r) => tab(r, t)).sort((a, b) => b.risk_level - a.risk_level);
    return HttpResponse.json(paged(items, request));
  }),
  endpoint('post', '/reviews/:id/publish', (_s, { params }) => {
    const r = reviews.find((v) => v.id === params.id);
    if (!r) return missing();
    reviews = reviews.map((v) =>
      v.id === r.id
        ? { ...v, status: 'published', held_reason: null, risk_level: 0, risk_score: 0 }
        : v,
    );
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint(
    'post',
    '/reviews/:id/hide',
    async (_s, { params, request }) => {
      const b = (await request.json()) as { reason: string };
      if (!b.reason) return invalid();
      reviews = reviews.map((v) =>
        v.id === params.id ? { ...v, status: 'hidden', hidden_reason: b.reason } : v,
      );
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
  endpoint(
    'post',
    '/reviews/:id/restore',
    (_s, { params }) => {
      reviews = reviews.map((v) =>
        v.id === params.id ? { ...v, status: 'published', hidden_reason: null } : v,
      );
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
  endpoint('put', '/reviews/:id/reply', async (_s, { params, request }) => {
    const b = (await request.json()) as { body: string };
    reviews = reviews.map((v) => (v.id === params.id ? { ...v, reply: b.body } : v));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('delete', '/reviews/:id/reply', (_s, { params }) => {
    reviews = reviews.map((v) => (v.id === params.id ? { ...v, reply: null } : v));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/ng-words', () => HttpResponse.json({ items: words })),
  endpoint('post', '/ng-words', async (_s, { request }) => {
    const b = (await request.json()) as NgWord;
    if (!b.word || words.some((w) => w.word === b.word)) return invalid();
    words = [...words, b].sort((x, y) => x.word.localeCompare(y.word));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint(
    'delete',
    '/ng-words/:word',
    (_s, { params }) => {
      words = words.filter((w) => w.word !== decodeURIComponent(String(params.word)));
      return new HttpResponse(null, { status: 204 });
    },
    { dangerous: true },
  ),
  endpoint('get', '/apps/:id/achievements', () => HttpResponse.json({ items: achievements })),
  endpoint('post', '/apps/:id/achievements', async (_s, { request }) => {
    const b = (await request.json()) as Achievement;
    achievements = [
      ...achievements,
      { ...b, id: crypto.randomUUID(), sort: achievements.length, unlocked_count: 0 },
    ];
    return HttpResponse.json({}, { status: 201 });
  }),
  endpoint('patch', '/achievements/:aid', async (_s, { params, request }) => {
    const b = (await request.json()) as Partial<Achievement>;
    if ('key' in b) return invalid();
    achievements = achievements.map((a) => (a.id === params.aid ? { ...a, ...b } : a));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('delete', '/achievements/:aid', (_s, { params }) => {
    achievements = achievements.filter((a) => a.id !== params.aid);
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('put', '/apps/:id/achievements/order', async (_s, { request }) => {
    const b = (await request.json()) as { ids: string[] };
    achievements = b.ids.map((id, i) => ({ ...achievements.find((a) => a.id === id)!, sort: i }));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/apps/:id/leaderboards', () => HttpResponse.json({ items: boards })),
  endpoint('post', '/apps/:id/leaderboards', async (_s, { request }) => {
    const b = (await request.json()) as Leaderboard;
    boards = [...boards, { ...b, id: crypto.randomUUID(), score_count: 0 }];
    return HttpResponse.json({}, { status: 201 });
  }),
  endpoint('patch', '/leaderboards/:lid', async (_s, { params, request }) => {
    const b = (await request.json()) as Partial<Leaderboard>;
    if ('key' in b || 'sort_order' in b) return invalid();
    boards = boards.map((x) => (x.id === params.lid ? { ...x, ...b } : x));
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('delete', '/leaderboards/:lid', (_s, { params }) => {
    boards = boards.filter((x) => x.id !== params.lid);
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/leaderboards/:lid/top', () =>
    HttpResponse.json({
      items: [
        {
          user_id: 'u-demo',
          display_name: 'たろう',
          score: 1200,
          status: 'ok',
          submitted_at: now(),
        },
      ],
    }),
  ),
  endpoint(
    'delete',
    '/leaderboards/:lid/scores/:user',
    () => new HttpResponse(null, { status: 204 }),
    { dangerous: true },
  ),
  endpoint('get', '/crash-groups', (_s, { request }) => {
    const status = new URL(request.url).searchParams.get('status');
    const items = crashes
      .filter((c) => !status || c.status === status)
      .map(({ sample_stack, ...c }) => {
        void sample_stack;
        return c;
      });
    return HttpResponse.json({ items });
  }),
  endpoint('get', '/crash-groups/:fp', (_s, { params }) => {
    const group = crashes.find((c) => c.fingerprint === params.fp);
    if (!group) return missing();
    return HttpResponse.json({
      group,
      by_version: [{ key: '300', count: 12 }],
      by_os: [{ key: 'Android 14', count: 12 }],
    });
  }),
  endpoint('post', '/crash-groups/:fp/close', (_s, { params }) => {
    const g = crashes.find((c) => c.fingerprint === params.fp);
    if (g) g.status = 'closed';
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('post', '/crash-groups/:fp/reopen', (_s, { params }) => {
    const g = crashes.find((c) => c.fingerprint === params.fp);
    if (g) g.status = 'open';
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/ops-records', () => HttpResponse.json({ items: ops })),
  endpoint(
    'post',
    '/ops-records',
    async (_s, { request }) => {
      const b = (await request.json()) as { kind: string; ok: boolean; detail: string };
      if (!b.kind || typeof b.ok !== 'boolean' || !b.detail) return invalid();
      ops.unshift({
        id: ops.length + 1,
        ...b,
        recorded_by: 'mock@example.test',
        created_at: now(),
      });
      return HttpResponse.json({}, { status: 201 });
    },
    { dangerous: true },
  ),
  endpoint('get', '/launcher/catalog', () =>
    HttpResponse.json({
      count: 3,
      required: 20,
      remaining: 17,
      items: [
        { id: 'w1', name: '30日王国', genre: 'game', version: '3.0.0' },
        { id: 'w2', name: 'ザ・ムーブ', genre: 'tool', version: '1.0.0' },
        { id: 'w3', name: 'ミックしょい！', genre: 'game', version: '1.5.2' },
      ],
      genres: { game: 2, tool: 1 },
    }),
  ),
];
