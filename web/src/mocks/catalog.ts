import { http, HttpResponse } from 'msw';
import { apps, genres, ownedAt, detail, legal, notices, faq, readState } from './data';
import { guard, error, paged } from './http';

export const catalogHandlers = [
  http.get('/v1/ranking', ({ request }) => {
    const query = new URL(request.url).searchParams;
    const items = apps
      .filter((app) => !query.get('genre') || app.genre === query.get('genre'))
      .filter((app) => !query.get('os') || app.platforms.some((p) => p === query.get('os')))
      .map((app, i) => ({ rank: i + 1, app, value: apps.length - i }));
    return guard(request) ?? HttpResponse.json({ items });
  }),
  http.get('/v1/apps/:slug/reviews', ({ request }) => {
    return (
      guard(request) ??
      HttpResponse.json({
        summary: { count: 0, average: null, histogram: [0, 0, 0, 0, 0] },
        items: [],
        next_cursor: null,
      })
    );
  }),
  http.get(
    '/mock-image.svg',
    () =>
      new HttpResponse(
        '<svg xmlns="http://www.w3.org/2000/svg" width="320" height="180">' +
          '<rect width="320" height="180" fill="#ddd"/></svg>',
        { headers: { 'Content-Type': 'image/svg+xml' } },
      ),
  ),
  http.get(
    '/v1/apps/featured',
    ({ request }) =>
      guard(request) ??
      HttpResponse.json({
        featured: apps.slice(0, 4),
        new_arrivals: apps,
      }),
  ),
  http.get('/v1/apps', ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const q = new URL(request.url).searchParams;
    const term = q.get('q')?.toLowerCase() ?? '';
    const found = apps.filter(
      (app) =>
        (!term || (app.name + app.summary).toLowerCase().includes(term)) &&
        (!q.get('genre') || q.get('genre') === app.genre) &&
        (!q.get('os') || app.platforms.some((p) => p === q.get('os'))) &&
        q.get('price') !== 'paid',
    );
    if (q.get('sort') === 'popular') {
      const ranks = [
        'kingdom30',
        'mickshoi',
        'afile',
        'utamita-a',
        'wanwan-everyday',
        'schedule-chan',
      ];
      found.sort((a, b) => ranks.indexOf(a.slug) - ranks.indexOf(b.slug));
    }
    return HttpResponse.json(paged(found, request));
  }),
  http.get('/v1/apps/:slug/changelog', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const index = apps.findIndex((app) => app.slug === params.slug);
    if (index < 0) return error(404, 'not_found', '見つかりません');
    return HttpResponse.json(paged((await detail(false, index)).changelog, request));
  }),
  http.get('/v1/apps/:slug', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const index = apps.findIndex((app) => app.slug === params.slug);
    return index >= 0
      ? HttpResponse.json(await detail(state.logged && !!ownedAt(state, index), index))
      : error(404, 'not_found', '見つかりません');
  }),
  http.get('/v1/genres', ({ request }) => guard(request) ?? HttpResponse.json({ items: genres })),
  http.get(
    '/v1/notices',
    ({ request }) => guard(request) ?? HttpResponse.json(paged(notices, request)),
  ),
  http.get('/v1/notices/:id', ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const row = notices.find((x) => x.id === params.id);
    return row ? HttpResponse.json(row) : error(404, 'not_found', '見つかりません');
  }),
  http.get(
    '/v1/legal/required',
    ({ request }) =>
      guard(request) ?? HttpResponse.json({ items: legal.filter((d) => d.requires_consent) }),
  ),
  http.get('/v1/legal/:kind', ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const doc = legal.find((x) => x.kind === params.kind);
    return doc ? HttpResponse.json(doc) : error(404, 'not_found', '見つかりません');
  }),
  http.get('/v1/faqs', ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const q = new URL(request.url).searchParams;
    const match =
      (!q.get('q') || faq.title.includes(q.get('q')!) || faq.body_md.includes(q.get('q')!)) &&
      (!q.get('app') || faq.app_slug === q.get('app') || faq.app_slug === null);
    return HttpResponse.json(paged(match ? [faq] : [], request));
  }),
  http.get(
    '/v1/faqs/:slug',
    ({ request, params }) =>
      guard(request) ??
      (params.slug === faq.slug
        ? HttpResponse.json(faq)
        : error(404, 'not_found', '見つかりません')),
  ),
];
