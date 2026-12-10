import type { AdminTicket, AdminUser, AuditLog, SecurityEvent } from '../lib/types';

const id = (n: number) => '00000000-0000-4000-8000-' + String(n).padStart(12, '0');
const ago = (hours: number) => new Date(Date.now() - hours * 3600000).toISOString();

// 既存の操作試験用fixtureを先頭に残し、架空の運用データだけを追加する。
export function seedActivity(user: AdminUser, ticket: AdminTicket, event: SecurityEvent) {
  const users: AdminUser[] = [
    user,
    ...Array.from(
      { length: 14 },
      (_, i): AdminUser => ({
        id: id(1000 + i),
        email: 'preview-user-' + (i + 2) + '@example.test',
        display_name: '確認用利用者 ' + (i + 2),
        status: i === 3 ? 'suspended' : i === 7 ? 'delete_pending' : 'active',
        created_at: ago(24 * (i + 1)),
        email_verified: i % 4 !== 0,
        is_tester: i % 5 === 0,
        identities: i % 3 === 0 ? ['google'] : [],
        locked_until: null,
        download_suspended_until: null,
        delete_requested_at: i === 7 ? ago(12) : null,
        entitlements: [],
        sessions: [
          { id: id(2000 + i), device_label: '確認用端末', last_seen_at: ago(i + 1), ip: null },
        ],
        recent_security_events: [],
      }),
    ),
  ];
  const rows: [string, AdminTicket['status'], AdminTicket['priority'], string][] = [
    ['account', 'waiting', 'normal', '確認メールが届かない'],
    ['request', 'open', 'low', '検索機能の改善要望'],
    ['report', 'open', 'high', '不適切な掲載情報の報告'],
    ['other', 'closed', 'low', '利用方法について'],
    ['bug', 'waiting', 'high', '更新後に画面が止まる'],
    ['account', 'closed', 'normal', 'ログイン方法の確認'],
    ['request', 'open', 'normal', '通知設定の追加希望'],
    ['bug', 'open', 'normal', 'ダウンロードが途中で止まる'],
    ['other', 'closed', 'low', '対応OSについて'],
  ];
  const tickets: AdminTicket[] = [
    ticket,
    ...rows.map(
      ([category, status, priority, subject], i): AdminTicket => ({
        id: id(3000 + i),
        number: i + 2,
        category,
        status,
        priority,
        subject,
        email: users[i + 1].email,
        app_slug: i % 2 === 0 ? ticket.app_slug : null,
        updated_at: ago(i + 1),
        user_id: users[i + 1].id,
        messages: [
          { id: 1, author: 'user', body: '【模擬】' + subject, created_at: ago(i + 2) },
          ...(status !== 'open'
            ? [
                {
                  id: 2,
                  author: 'admin' as const,
                  body: '【模擬】内容を確認しました。',
                  created_at: ago(i + 1),
                },
              ]
            : []),
        ],
      }),
    ),
  ];
  const kinds: SecurityEvent['kind'][] = [
    'login_failed',
    'login_locked',
    'totp_failed',
    'token_reuse',
    'dl_rate',
    'webhook_bad_sig',
    'monitor_warn',
  ];
  const severities: SecurityEvent['severity'][] = ['info', 'warn', 'high', 'critical'];
  const events: SecurityEvent[] = [
    event,
    ...kinds.map(
      (kind, i): SecurityEvent => ({
        id: i + 2,
        at: ago(i + 1),
        kind,
        severity: severities[i % severities.length],
        user_id: i < 5 ? users[i + 1].id : null,
        ip: '192.0.2.' + (i + 1),
        detail: { mock: true, count: i + 2 },
        action: null,
        handled_at: i % 2 === 0 ? ago(i) : null,
        handled_note: i % 2 === 0 ? '模擬対応済み' : null,
      }),
    ),
  ];
  for (const u of users.slice(1)) {
    u.recent_security_events = events.filter((e) => e.user_id === u.id);
  }
  const actions = [
    'login',
    'app_update',
    'release_approve',
    'ticket_reply',
    'notice_publish',
    'legal_publish',
  ];
  const actors = ['admin', 'user', 'system', 'github'];
  const audit: AuditLog[] = Array.from({ length: 30 }, (_, i) => ({
    id: 30 - i,
    at: ago(i * 5),
    actor_type: actors[i % actors.length],
    actor_id: i % 4 === 1 ? users[i % users.length].id : null,
    action: actions[i % actions.length],
    target_type: i % 2 === 0 ? 'app' : 'user',
    target_id: i % 2 === 0 ? id(1) : users[i % users.length].id,
    detail: { mock: true, sequence: 30 - i },
  }));
  return { users, tickets, events, audit };
}
