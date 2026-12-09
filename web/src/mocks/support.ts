import { http, HttpResponse } from 'msw';
import { faq, readState, save, token, now } from './data';
import { guard, error } from './http';
import { validEmail } from '../lib/model';
import type { TicketCategory, TicketView } from '../lib/types';

export const supportHandlers = [
  http.post('/v1/support/suggest', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const b = (await request.json()) as { subject: string; body: string; app_slug?: string };
    const match = /ログイン|パスワード|入れない/.test(b.subject + ' ' + b.body);
    return HttpResponse.json({ items: match ? [{ slug: faq.slug, title: faq.title }] : [] });
  }),
  http.post('/v1/support/tickets', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const b = (await request.json()) as {
      category: TicketCategory;
      subject: string;
      body: string;
      email?: string;
    };
    if (!state.logged && !validEmail(b.email ?? ''))
      return error(400, 'invalid_email', 'メールが必要です');
    if (!b.subject.trim() || !b.body.trim() || [...b.body].length > 4000)
      return error(400, 'invalid_request', '本文を確認してください');
    const view: TicketView = {
      number: state.tickets.length + 1,
      category: b.category,
      subject: b.subject,
      status: 'open',
      messages: [{ author: 'user', body: b.body, created_at: now() }],
    };
    state.tickets.push({ view, owner: state.logged ? state.user.id : null, key: token() });
    save(state);
    return HttpResponse.json(
      { number: view.number, status: 'open', auto_reply: null },
      { status: 201 },
    );
  }),
  http.get('/v1/support/tickets/:number', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const row = state.tickets.find((t) => t.view.number === Number(params.number));
    const key = new URL(request.url).searchParams.get('key');
    if (!row || !(row.key === key || (state.logged && row.owner === state.user.id)))
      return error(403, 'no_entitlement', '閲覧できません');
    return HttpResponse.json(row.view);
  }),
  http.post('/v1/support/tickets/:number/messages', async ({ request, params }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const row = state.tickets.find((t) => t.view.number === Number(params.number));
    const b = (await request.json()) as { body: string; key?: string };
    if (!row || !(row.key === b.key || (state.logged && row.owner === state.user.id)))
      return error(403, 'no_entitlement', '閲覧できません');
    if (row.view.status === 'closed') return error(409, 'closed', 'チケットは終了しています');
    row.view.messages.push({ author: 'user', body: b.body, created_at: now() });
    save(state);
    return HttpResponse.json(row.view, { status: 201 });
  }),
];
