import { http, HttpResponse } from 'msw';
import { apps, notices } from './data';
import { defaults } from '../lib/driven';

export const drivenHandlers = [
  http.get('/v1/app/config', () => HttpResponse.json(defaults)),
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
      ].filter((section) => section.items.length),
    });
  }),
];
