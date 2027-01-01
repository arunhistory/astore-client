import { HttpResponse } from 'msw';
import { endpoint, invalid } from './http';
import { errors, keys, type Config, type Section } from '../lib/driven';
const initial: Section[] = [
  {
    id: 'mock-one',
    position: 0,
    title: 'おすすめ',
    kind: 'featured',
    params: { limit: 5 },
    enabled: true,
    platform: 'all',
    starts_at: null,
    ends_at: null,
  },
  {
    id: 'mock-two',
    position: 1,
    title: '新着',
    kind: 'new',
    params: { limit: 5 },
    enabled: true,
    platform: 'all',
    starts_at: null,
    ends_at: null,
  },
];
const defaultConfig: Config = {
  maintenance: { enabled: false, message: '' },
  announcement: null,
  min_store_version_code: 0,
  texts: {},
  payments: {
    enabled: false,
    consumable_enabled: false,
    subscription_enabled: false,
    methods: ['Card'],
    konbini_term_days: 3,
    transfer_term_days: 3,
  },
};
const read = <T>(key: string, fallback: T): T => {
  try {
    return JSON.parse(sessionStorage.getItem(key) ?? 'null') ?? fallback;
  } catch {
    return fallback;
  }
};
const sections = () => read('astore-driven-sections', initial);
const config = () => read('astore-driven-config', defaultConfig);
export const drivenHandlers = [
  endpoint('get', '/home-sections', () => HttpResponse.json({ items: sections() })),
  endpoint('put', '/home-sections', async (_, { request }) => {
    const body = (await request.json()) as { items: Section[] };
    if (!Array.isArray(body.items)) return invalid();
    const fields = errors(body.items);
    if (Object.keys(fields).length)
      return HttpResponse.json(
        {
          error: {
            code: 'invalid_request',
            message: '入力を確認してください',
            retry_after: null,
            fields,
          },
        },
        { status: 400 },
      );
    const items = body.items.map((item) => ({ ...item, id: item.id || crypto.randomUUID() }));
    sessionStorage.setItem('astore-driven-sections', JSON.stringify(items));
    return HttpResponse.json({ items });
  }),
  endpoint('get', '/client-config', () => HttpResponse.json(config())),
  endpoint('put', '/client-config', async (_, { request }) => {
    // 本物と同じく、送った項目だけを置き換える。
    const body = { ...config(), ...((await request.json()) as Partial<Config>) };
    if (Object.keys(body.texts).some((key) => !keys.includes(key))) return invalid();
    sessionStorage.setItem('astore-driven-config', JSON.stringify(body));
    return HttpResponse.json(body);
  }),
  endpoint('get', '/home-preview', (_, { request }) => {
    const platform = new URL(request.url).searchParams.get('platform');
    return HttpResponse.json({
      version: '0000000000000001',
      sections: sections().map((s) => ({
        id: s.id,
        kind: s.kind,
        title: s.title,
        more: sectionMore(s),
        hidden:
          !s.enabled ||
          (s.platform !== 'all' && s.platform !== platform) ||
          Boolean(s.starts_at && Date.parse(s.starts_at) > Date.now()) ||
          Boolean(s.ends_at && Date.parse(s.ends_at) <= Date.now()),
        items: s.kind === 'age_popular' ? [] : [{ name: '30日王国' }],
        ...(s.kind === 'age_popular' ? { limit: s.params.limit ?? 10 } : {}),
      })),
    });
  }),
];

function sectionMore(s: Section) {
  switch (s.kind) {
    case 'featured':
      return { list: 'featured' };
    case 'ranking':
    case 'genre':
      return {
        list: 'apps',
        sort: 'popular',
        ...(s.params.genre ? { genre: s.params.genre } : {}),
      };
    case 'new':
      return { list: 'apps', sort: 'new' };
    default:
      return null;
  }
}
