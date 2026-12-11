import { HttpResponse } from 'msw';
import { endpoint, missing, invalid, paged, match } from './http';
import { now, audit } from './data';
import type { AdminFaq, KnownIssue, SupportRule } from './data';
import type { AdminTicket } from '../lib/types';

export const supportHandlers = [
  endpoint('get', '/tickets', (state, { request }) => {
    const q = new URL(request.url).searchParams;
    const rows = state.tickets
      .filter(
        (t) =>
          ['status', 'category', 'priority'].every(
            (k) => !q.get(k) || t[k as keyof AdminTicket] === q.get(k),
          ) && [t.subject, t.email, t.number].some((v) => match(v, q.get('q'))),
      )
      .map(({ id, number, category, priority, status, subject, email, app_slug, updated_at }) => ({
        id,
        number,
        category,
        priority,
        status,
        subject,
        email,
        app_slug,
        updated_at,
      }));
    return HttpResponse.json(paged(rows, request));
  }),
  endpoint('get', '/tickets/:id', (state, { params }) => {
    const row = state.tickets.find((t) => t.id === params.id);
    return row ? HttpResponse.json(row) : missing();
  }),
  endpoint('post', '/tickets/:id/reply', async (state, { params, request }) => {
    const row = state.tickets.find((t) => t.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as {
      body: string;
      status?: 'waiting' | 'resolved' | 'closed';
    };
    if (!b.body?.trim() || row.status === 'closed' || row.status === 'resolved') return invalid();
    row.messages.push({
      id: row.messages.length + 1,
      author: 'admin',
      body: b.body,
      created_at: now(),
    });
    if (b.status) row.status = b.status;
    row.updated_at = now();
    audit(state, 'ticket_reply', row.id);
    return HttpResponse.json(row);
  }),
  endpoint('patch', '/tickets/:id', async (state, { params, request }) => {
    const row = state.tickets.find((t) => t.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as Partial<
      Pick<AdminTicket, 'status' | 'priority' | 'category'>
    >;
    Object.assign(row, b, { updated_at: now() });
    return HttpResponse.json(row);
  }),
  endpoint('post', '/tickets/:id/to-faq', async (state, { params, request }) => {
    if (!state.tickets.some((t) => t.id === params.id)) return missing();
    const b = (await request.json()) as {
      slug: string;
      title: string;
      body_md: string;
      app_id?: string;
    };
    const faq = {
      slug: b.slug,
      title: b.title,
      body_md: b.body_md,
      app_slug: state.apps.find((a) => a.id === b.app_id)?.slug ?? null,
    };
    state.faqs.push({ ...faq, sort_order: state.faqs.length });
    return HttpResponse.json(faq, { status: 201 });
  }),
  endpoint('get', '/faqs', (state, { request }) => {
    const rows = [...state.faqs].sort((a, b) => a.sort_order - b.sort_order);
    return HttpResponse.json(paged(rows, request));
  }),
  endpoint('post', '/faqs', async (state, { request }) => {
    const b = (await request.json()) as AdminFaq;
    state.faqs.push(b);
    return HttpResponse.json(b, { status: 201 });
  }),
  endpoint('patch', '/faqs/:slug', async (state, { params, request }) => {
    const row = state.faqs.find((f) => f.slug === params.slug);
    if (!row) return missing();
    Object.assign(row, await request.json());
    return HttpResponse.json(row);
  }),
  endpoint('delete', '/faqs/:slug', (state, { params }) => {
    state.faqs = state.faqs.filter((f) => f.slug !== params.slug);
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/known-issues', (state, { request }) =>
    HttpResponse.json(paged(state.knownIssues, request)),
  ),
  endpoint('post', '/known-issues', async (state, { request }) => {
    const b = (await request.json()) as Omit<KnownIssue, 'id'>;
    const row = { ...b, id: crypto.randomUUID() };
    state.knownIssues.push(row);
    return HttpResponse.json(row, { status: 201 });
  }),
  endpoint('patch', '/known-issues/:id', async (state, { params, request }) => {
    const row = state.knownIssues.find((r) => r.id === params.id);
    if (!row) return missing();
    Object.assign(row, await request.json());
    return HttpResponse.json(row);
  }),
  endpoint('delete', '/known-issues/:id', (state, { params }) => {
    state.knownIssues = state.knownIssues.filter((r) => r.id !== params.id);
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/support-rules', (state) => HttpResponse.json({ items: state.supportRules })),
  endpoint('put', '/support-rules', async (state, { request }) => {
    const b = (await request.json()) as { items: SupportRule[] };
    state.supportRules = b.items;
    return HttpResponse.json({ items: state.supportRules });
  }),
];
