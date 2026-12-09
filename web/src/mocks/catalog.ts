import { http, HttpResponse } from 'msw';
import { demo, detail, legal, notices, faq, readState } from './data';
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
        featured: [demo],
        new_arrivals: [demo],
      }),
  ),
  http.get('/v1/apps', ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const q = new URL(request.url).searchParams;
    const found =
      (!q.get('q') || demo.name.includes(q.get('q')!)) &&
      (!q.get('genre') || q.get('genre') === demo.genre) &&
      (!q.get('os') || demo.platforms.some((p) => p === q.get('os'))) &&
      q.get('price') !== 'paid';
    return HttpResponse.json(paged(found ? [demo] : [], request));
  }),
  http.get('/v1/apps/:slug/changelog', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    if (params.slug !== demo.slug) return error(404, 'not_found', '見つかりません');
    return HttpResponse.json(paged((await detail(false)).changelog, request));
  }),
  http.get('/v1/apps/:slug', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    return params.slug === demo.slug
      ? HttpResponse.json(await detail(state.logged && state.owned))
      : error(404, 'not_found', '見つかりません');
  }),
  http.get(
    '/v1/genres',
    ({ request }) =>
      guard(request) ?? HttpResponse.json({ items: [{ id: 'game', name: 'ゲーム' }] }),
  ),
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
