import { HttpResponse } from 'msw';
import { endpoint, missing, invalid, paged, match } from './http';
import { now, audit, future } from './data';
import { canSendNotice } from '../lib/notice-mail';
import type { GuardRule } from './data';
import type { AdminNotice, LegalDoc, Dashboard, ServerStatus } from '../lib/types';

type NoticeInput = Pick<AdminNotice, 'kind' | 'title' | 'body_md' | 'owners_only' | 'publish_at'> &
  Partial<Pick<AdminNotice, 'app_id' | 'platforms'>> & { send_email?: boolean };
export const operationsHandlers = [
  endpoint('get', '/dashboard', (state) => {
    const value: Dashboard = {
      today: { acquires: 0, downloads: 0, busy: 0, signups: 0 },
      open_tickets: state.tickets.filter((t) => t.status === 'open').length,
      alerts: [],
      releases_in_progress: state.releases
        .filter((r) => r.state === 'rolling' || r.state === 'imported')
        .map((r) => ({
          release_id: r.id,
          app_slug: state.apps.find((a) => a.id === r.app_id)?.slug ?? '',
          platform: r.platform,
          state: r.state,
          rollout_percent: r.rollout_percent,
        })),
    };
    return HttpResponse.json(value);
  }),
  endpoint('get', '/server-status', (...[, { request }]) => {
    const count = new URL(request.url).searchParams.get('range') === '7d' ? 2016 : 288;
    const value: ServerStatus = {
      now: {
        load1: 0.2,
        mem_avail_mb: 1024,
        swap_used_mb: 0,
        disk_free_pct: 80,
        dl_active: 0,
        dl_slots: 4,
      },
      series: Array.from({ length: count }, (_, i) => ({
        at: future(-(count - 1 - i) * 300000),
        load1: 0.2,
        mem_avail_mb: 1024,
        disk_free_pct: 80,
        dl_active: 0,
        dl_busy: 0,
        api_req: 0,
        api_5xx: 0,
      })),
      backup: { last_success_at: now(), last_error: null },
      cert_expires_at: future(30 * 86400000),
    };
    return HttpResponse.json(value);
  }),
  endpoint('get', '/notices', (state, { request }) =>
    HttpResponse.json(paged(state.notices, request)),
  ),
  endpoint('post', '/notices', async (state, { request }) => {
    const b = (await request.json()) as NoticeInput;
    const { send_email, ...input } = b;
    if (send_email !== undefined && typeof send_email !== 'boolean') return invalid();
    const row: AdminNotice = {
      ...input,
      id: crypto.randomUUID(),
      app_id: b.app_id ?? null,
      platforms: b.platforms ?? null,
      app_slug: state.apps.find((a) => a.id === b.app_id)?.slug ?? null,
      published_at: b.publish_at,
    };
    state.notices.push(row);
    if (send_email && canSendNotice(row.kind)) {
      state.noticeEmails.push({
        notice_id: row.id,
        priority: row.kind === 'important' ? 'high' : 'low',
      });
    }
    return HttpResponse.json(row, { status: 201 });
  }),
  endpoint('patch', '/notices/:id', async (state, { params, request }) => {
    const row = state.notices.find((n) => n.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as NoticeInput;
    if (b.send_email !== undefined) return invalid();
    Object.assign(row, b, {
      app_slug: state.apps.find((a) => a.id === b.app_id)?.slug ?? null,
      published_at: b.publish_at,
    });
    return HttpResponse.json(row);
  }),
  endpoint('delete', '/notices/:id', (state, { params }) => {
    state.notices = state.notices.filter((n) => n.id !== params.id);
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('get', '/legal', (state) => HttpResponse.json({ items: state.legal })),
  endpoint('post', '/legal', async (state, { request }) => {
    const b = (await request.json()) as Pick<
      LegalDoc,
      'kind' | 'version' | 'body_md' | 'requires_consent'
    > & { publish_at: string };
    const doc: LegalDoc = {
      document_id: crypto.randomUUID(),
      kind: b.kind,
      version: b.version,
      body_md: b.body_md,
      requires_consent: b.requires_consent,
      published_at: b.publish_at,
    };
    state.legal.push({ ...doc, consent_count: 0 });
    return HttpResponse.json(doc, { status: 201 });
  }),
  endpoint('get', '/legal/:id/consents', (state, { params, request }) => {
    if (!state.legal.some((d) => d.document_id === params.id)) return missing();
    return HttpResponse.json(paged([], request));
  }),
  endpoint('get', '/security-events', (state, { request }) => {
    const q = new URL(request.url).searchParams;
    const rows = state.events.filter(
      (r) =>
        (!q.get('severity') || r.severity === q.get('severity')) &&
        (!q.get('kind') || r.kind === q.get('kind')) &&
        (!q.get('handled') || String(!!r.handled_at) === q.get('handled')),
    );
    return HttpResponse.json(paged(rows, request));
  }),
  endpoint('post', '/security-events/:id/handle', async (state, { params, request }) => {
    const row = state.events.find((r) => r.id === Number(params.id));
    if (!row) return missing();
    const b = (await request.json()) as { note: string; lift_action: boolean };
    if (!b.note?.trim()) return invalid();
    row.handled_at = now();
    row.handled_note = b.note;
    if (b.lift_action) {
      const user = state.users.find((u) => u.id === row.user_id);
      if (user) {
        user.download_suspended_until = null;
        user.recent_security_events = user.recent_security_events.map((event) =>
          event.id === row.id ? row : event,
        );
      }
    }
    audit(state, 'handle_security', String(row.id));
    return HttpResponse.json(row);
  }),
  endpoint('get', '/guard-rules', (state) => HttpResponse.json({ items: state.guardRules })),
  endpoint('put', '/guard-rules', async (state, { request }) => {
    const b = (await request.json()) as { items: GuardRule[] };
    if (!Array.isArray(b.items)) return invalid();
    state.guardRules = b.items;
    return HttpResponse.json({ items: state.guardRules });
  }),
  endpoint('get', '/audit-logs', (state, { request }) => {
    const q = new URL(request.url).searchParams;
    const rows = state.audit.filter(
      (r) =>
        (!q.get('actor_type') || r.actor_type === q.get('actor_type')) &&
        match(r.action, q.get('action')) &&
        match(r.target_id, q.get('target_id')) &&
        (!q.get('from') || Date.parse(r.at) >= Date.parse(q.get('from')!)) &&
        (!q.get('to') || Date.parse(r.at) <= Date.parse(q.get('to')!)),
    );
    return HttpResponse.json(paged(rows, request));
  }),
  endpoint('get', '/audit-logs/verify', (state) =>
    HttpResponse.json({
      ok: true,
      checked: state.audit.length,
      broken_at_id: null,
      checked_at: now(),
    }),
  ),
];
