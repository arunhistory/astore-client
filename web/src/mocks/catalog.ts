import { http, HttpResponse } from 'msw';
import { apps, genres, ownedAt, detail, legal, notices, faqs, readState } from './data';
import { guard, error, paged } from './http';

export const catalogHandlers = [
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
    const term = q.get('q') ?? '';
    const app = q.get('app');
    const found = faqs.filter(
      (faq) =>
        (!term || faq.title.includes(term) || faq.body_md.includes(term)) &&
        (!app || faq.app_slug === app || faq.app_slug === null),
    );
    return HttpResponse.json(paged(found, request));
  }),
  http.get('/v1/faqs/:slug', ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const row = faqs.find((faq) => faq.slug === params.slug);
    return row ? HttpResponse.json(row) : error(404, 'not_found', '見つかりません');
  }),
];
