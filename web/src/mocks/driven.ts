import { http, HttpResponse } from 'msw';
import { apps, notices, readState, ownedAt } from './data';
import { defaults } from '../lib/driven';

export const drivenHandlers = [
  http.get('/v1/me/age-popular', async ({ request }) => {
    const state = await readState();
    const q = new URL(request.url).searchParams;
    if (!state.logged || state.user.profile_required)
      return new HttpResponse(null, { status: 204 });
    const platform = q.get('platform');
    const limit = Number(q.get('limit') ?? 10);
    const candidates =
      platform === 'windows' && sessionStorage.getItem('wp18-shelf') === 'true'
        ? apps.map((app) => ({
            ...app,
            platforms: [...new Set([...app.platforms, 'windows' as const])],
          }))
        : apps;
    const items = candidates
      .filter((app, i) => app.platforms.some((p) => p === platform) && !ownedAt(state, i))
      .slice(0, limit);
    return items.length < 3
      ? new HttpResponse(null, { status: 204 })
      : HttpResponse.json({ items });
  }),
  http.get('/v1/app/config', () => {
    // 試験用：ランチャーの公開状態を切り替える（20 §2.3）。
    const published = sessionStorage.getItem('wp30-launcher') === 'published';
    return HttpResponse.json({
      ...defaults,
      windows_launcher: {
        published,
        store_url: published ? 'https://apps.microsoft.com/detail/9NPENACE0001' : '',
      },
    });
  }),
  http.get('/v1/app/home', ({ request }) => {
    const platform = new URL(request.url).searchParams.get('platform');
    const items = apps.filter((app) =>
      app.platforms.includes(platform === 'pc' ? 'windows' : 'android'),
    );
    return HttpResponse.json({
      version: '0000000000000001',
      sections: [
        {
          id: 'banner',
          kind: 'banner',
          title: '今日の特集',
          caption: items[0]?.summary,
          items: items.slice(0, 1),
          more: null,
        },
        {
          id: 'featured',
          kind: 'featured',
          title: 'ある〜んのおすすめ',
          items,
          more: { list: 'featured' },
        },
        {
          id: 'new',
          kind: 'new',
          title: '新着',
          items,
          more: { list: 'apps', sort: 'new' },
        },
        {
          id: 'ranking',
          kind: 'ranking',
          title: '人気ランキング',
          items,
          more: { list: 'apps', sort: 'popular' },
        },
        { id: 'notice', kind: 'notice', title: 'お知らせ', items: notices, more: null },
        {
          id: 'age-popular',
          kind: 'age_popular',
          title: 'あなたと同じ年代で人気',
          items: [],
          limit: 10,
          more: null,
        },
      ].filter((section) => section.items.length || section.kind === 'age_popular'),
    });
  }),
];
