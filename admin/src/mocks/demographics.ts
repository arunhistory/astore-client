import { HttpResponse } from 'msw';
import { endpoint, invalid } from './http';
import { ages, genders } from '../lib/demographics';
export const demographicsHandlers = [
  endpoint('get', '/stats/demographics', (_, { request }) => {
    const q = new URL(request.url).searchParams;
    if (!q.get('from') || !q.get('to') || q.has('metric')) return invalid();
    return HttpResponse.json({
      cells: ages.flatMap(([age_band], i) =>
        genders.map(([gender], j) => ({
          age_band,
          gender,
          count: i === 2 && j === 0 ? null : i === 3 && j === 1 ? 12 : 0,
        })),
      ),
      total: 15,
      masked: true,
    });
  }),
  endpoint('get', '/stats/demographics/top', (state, { request }) => {
    const q = new URL(request.url).searchParams;
    if (q.has('metric') || q.has('app_id')) return invalid();
    return HttpResponse.json(
      state.apps.slice(0, 20).map((app, i) => ({
        app_id: app.id,
        slug: app.slug,
        name: app.name,
        count: i === 0 ? null : 0,
      })),
    );
  }),
  endpoint('get', '/stats/demographics/series', (_, { request }) => {
    const q = new URL(request.url).searchParams;
    if (q.has('metric')) return invalid();
    return HttpResponse.json(
      [
        { period: q.get('from'), count: 12 },
        { period: q.get('to'), count: null },
      ].filter((p, i, a) => i === 0 || p.period !== a[0].period),
    );
  }),
];
