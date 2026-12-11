import { http, HttpResponse } from 'msw';
import { readState, save, newUser, sha256, legal, time, id, now } from './data';
import { guard, error } from './http';
import { featureError } from './config';
import { validEmail, validName, validPassword, safeReturn } from '../lib/model';
import type { Me, SignupReq } from '../lib/types';

type Context = { request: Request };
type State = Awaited<ReturnType<typeof readState>>;
function auth(state: State) {
  return state.logged ? undefined : error(401, 'unauthenticated', 'ログインしてください');
}
function reauth(state: State) {
  return (
    auth(state) ??
    (Date.parse(state.user.reauth_valid_until ?? '') > Date.now()
      ? undefined
      : error(403, 'reauth_required', '再認証してください'))
  );
}
function wrap(fn: (state: State, context: Context) => Promise<Response> | Response) {
  return async (ctx: Context) => {
    const denied = guard(ctx.request) ?? featureError(ctx.request);
    if (denied) return denied;
    const state = await readState();
    const result = await fn(state, ctx);
    save(state);
    return result;
  };
}
const userJson = (state: State, status = 200) => HttpResponse.json(state.user, { status });

export const authHandlers = [
  http.get(
    '/v1/me',
    wrap((state) => auth(state) ?? userJson(state)),
  ),
  http.post(
    '/v1/auth/signup',
    wrap(async (state, { request }) => {
      const b = (await request.json()) as SignupReq;
      if (!validEmail(b.email))
        return error(400, 'invalid_email', 'メールが不正です', null, { email: 'invalid' });
      if (!validPassword(b.password))
        return error(400, 'weak_password', 'パスワードは10〜128文字です', null, {
          password: 'weak',
        });
      if (!validName(b.display_name))
        return error(400, 'invalid_request', '表示名が不正です', null, { display_name: 'invalid' });
      if (
        !legal.filter((d) => d.requires_consent).every((d) => b.consents.includes(d.document_id))
      ) {
        return error(400, 'consent_required', '規約に同意してください', null, {
          consents: 'required',
        });
      }
      if (state.user.email.toLowerCase() === b.email.toLowerCase())
        return error(400, 'email_taken', '登録済みです', null, { email: 'taken' });
      state.user = { ...newUser(b.email, b.display_name), marketing_email: b.marketing_email };
      state.passwordHash = await sha256(b.password);
      state.logged = true;
      state.owned = false;
      state.extraOwned = {};
      state.acquiredAt = null;
      state.downloads = {};
      state.verifiedTokenUsed = false;
      state.resendAt = Date.now() + 60000;
      return userJson(state, 201);
    }),
  ),
  http.post(
    '/v1/auth/login',
    wrap(async (state, { request }) => {
      const b = (await request.json()) as { email: string; password: string };
      if (b.email === 'busy@example.test' && !state.busyOnce) {
        state.busyOnce = true;
        return error(503, 'busy', '混雑しています', 1);
      }
      if (b.email !== state.user.email || (await sha256(b.password)) !== state.passwordHash) {
        return error(401, 'invalid_credentials', 'メールアドレスまたはパスワードが違います');
      }
      state.logged = true;
      state.user.status = 'active';
      state.user.purge_at = null;
      state.user.reauth_valid_until = null;
      return userJson(state);
    }),
  ),
  http.post(
    '/v1/auth/verify-email',
    wrap(async (state, { request }) => {
      const b = (await request.json()) as { token: string };
      if (b.token !== 'mock-verify') return error(400, 'token_invalid', '確認リンクが無効です');
      if (state.verifiedTokenUsed) return error(400, 'token_used', '確認リンクは使用済みです');
      state.verifiedTokenUsed = true;
      state.user.email_verified = true;
      return userJson(state);
    }),
  ),
  http.post(
    '/v1/auth/resend-verification',
    wrap((state) => {
      const denied = auth(state);
      if (denied) return denied;
      if (state.user.email_verified) {
        return HttpResponse.json({ next_allowed_at: now() }, { status: 202 });
      }
      if ((state.resendQuotaUntil ?? 0) > Date.now()) {
        return error(
          429,
          'rate_limited',
          '確認メールの送信が混み合っています。時間をおいて再送してください',
          Math.ceil(((state.resendQuotaUntil ?? 0) - Date.now()) / 1000),
        );
      }
      if (Date.now() < state.resendAt)
        return error(
          429,
          'rate_limited',
          '時間をおいて再試行してください',
          Math.ceil((state.resendAt - Date.now()) / 1000),
        );
      state.resendAt = Date.now() + 60000;
      return HttpResponse.json(
        { next_allowed_at: new Date(state.resendAt).toISOString() },
        { status: 202 },
      );
    }),
  ),
  http.post(
    '/v1/auth/logout',
    wrap((state) => {
      state.logged = false;
      state.user.reauth_valid_until = null;
      return new HttpResponse(null, { status: 204 });
    }),
  ),
  http.post(
    '/v1/auth/password-reset/request',
    wrap(() => HttpResponse.json({}, { status: 202 })),
  ),
  http.post(
    '/v1/auth/password-reset/confirm',
    wrap(async (state, { request }) => {
      const b = (await request.json()) as { token: string; password: string };
      if (b.token !== 'mock-reset') return error(400, 'token_invalid', '再設定リンクが無効です');
      if (state.resetTokenUsed) return error(400, 'token_used', '再設定リンクは使用済みです');
      if (!validPassword(b.password))
        return error(400, 'weak_password', 'パスワードは10〜128文字です');
      state.passwordHash = await sha256(b.password);
      state.resetTokenUsed = true;
      state.logged = false;
      return HttpResponse.json({});
    }),
  ),
  http.post(
    '/v1/auth/reauth',
    wrap(async (state, { request }) => {
      const denied = auth(state);
      if (denied) return denied;
      const b = (await request.json()) as { password: string };
      if ((await sha256(b.password)) !== state.passwordHash)
        return error(401, 'invalid_credentials', '再認証できませんでした');
      state.user.reauth_valid_until = time(600000);
      return HttpResponse.json({ reauth_valid_until: state.user.reauth_valid_until });
    }),
  ),
  http.get(
    '/v1/auth/google/start',
    wrap((state, { request }) => {
      const q = new URL(request.url).searchParams;
      if (q.get('reauth') === '1' && state.logged) state.user.reauth_valid_until = time(600000);
      else if (state.user.identities.includes('google')) {
        state.logged = true;
      } else {
        state.googlePending = {
          email: 'google@example.test',
          name: 'Google模擬利用者',
          expires_at: time(600000),
        };
        state.logged = false;
        return new HttpResponse(null, {
          status: 302,
          headers: {
            Location:
              '/signup/google' +
              (safeReturn(q.get('return_to')).startsWith('/app-login?')
                ? '?return_to=' + encodeURIComponent(safeReturn(q.get('return_to')))
                : ''),
          },
        });
      }
      return new HttpResponse(null, {
        status: 302,
        headers: { Location: safeReturn(q.get('return_to')) },
      });
    }),
  ),
  http.get(
    '/v1/auth/google/pending',
    wrap((state) => {
      if (!state.googlePending || Date.parse(state.googlePending.expires_at) <= Date.now()) {
        return error(400, 'signup_expired', 'Google登録の期限が切れました');
      }
      return HttpResponse.json(state.googlePending);
    }),
  ),
  http.post(
    '/v1/auth/google/complete',
    wrap(async (state, { request }) => {
      const pending = state.googlePending;
      if (!pending || Date.parse(pending.expires_at) <= Date.now()) {
        return error(400, 'signup_expired', 'Google登録の期限が切れました');
      }
      const b = (await request.json()) as Pick<
        SignupReq,
        'display_name' | 'consents' | 'marketing_email'
      >;
      if (!validName(b.display_name)) return error(400, 'invalid_request', '表示名が不正です');
      if (
        !legal.filter((d) => d.requires_consent).every((d) => b.consents.includes(d.document_id))
      ) {
        return error(400, 'consent_required', '規約に同意してください');
      }
      state.user = {
        ...newUser(pending.email, b.display_name),
        email_verified: true,
        has_password: false,
        identities: ['google'],
        marketing_email: b.marketing_email,
      };
      delete state.googlePending;
      state.passwordHash = '';
      state.logged = true;
      state.owned = false;
      state.extraOwned = {};
      state.acquiredAt = null;
      state.downloads = {};
      return userJson(state, 201);
    }),
  ),
  http.get(
    '/v1/me/identities/google/link',
    wrap((state, { request }) => {
      const q = new URL(request.url).searchParams;
      if (reauth(state))
        return new HttpResponse(null, {
          status: 302,
          headers: { Location: '/account?error=reauth_required' },
        });
      state.user.identities = ['google'];
      return new HttpResponse(null, {
        status: 302,
        headers: { Location: safeReturn(q.get('return_to')) },
      });
    }),
  ),
  http.patch(
    '/v1/me',
    wrap(async (state, { request }) => {
      const denied = auth(state);
      if (denied) return denied;
      const b = (await request.json()) as Pick<Partial<Me>, 'display_name' | 'marketing_email'>;
      if (b.display_name !== undefined) state.user.display_name = b.display_name;
      if (b.marketing_email !== undefined) state.user.marketing_email = b.marketing_email;
      return userJson(state);
    }),
  ),
  http.post(
    '/v1/me/email',
    wrap(async (state, { request }) => {
      const denied = reauth(state);
      if (denied) return denied;
      const b = (await request.json()) as { new_email: string };
      if (!validEmail(b.new_email)) return error(400, 'invalid_email', 'メールが不正です');
      state.user.pending_email = b.new_email;
      state.emailChange = { expires_at: time(86400000), used: false };
      return HttpResponse.json({}, { status: 202 });
    }),
  ),
  http.post(
    '/v1/me/email/confirm',
    wrap(async (state, { request }) => {
      const b = (await request.json()) as { token: string };
      if (b.token === 'mock-email-expired') {
        return error(400, 'token_expired', '確認リンクの期限が切れました');
      }
      if (b.token !== 'mock-email-change' || !state.emailChange) {
        return error(400, 'token_invalid', '確認リンクが無効です');
      }
      if (state.emailChange.used) return error(400, 'token_used', '確認リンクは使用済みです');
      if (Date.parse(state.emailChange.expires_at) <= Date.now()) {
        return error(400, 'token_expired', '確認リンクの期限が切れました');
      }
      if (!state.user.pending_email) return error(400, 'token_invalid', '確認リンクが無効です');
      state.user.email = state.user.pending_email;
      state.user.pending_email = null;
      state.user.email_verified = true;
      state.emailChange.used = true;
      return userJson(state);
    }),
  ),
  http.post(
    '/v1/me/password',
    wrap(async (state, { request }) => {
      const denied = reauth(state);
      if (denied) return denied;
      const b = (await request.json()) as { new_password: string };
      if (!validPassword(b.new_password))
        return error(400, 'weak_password', 'パスワードは10〜128文字です');
      state.passwordHash = await sha256(b.new_password);
      state.user.has_password = true;
      return HttpResponse.json({});
    }),
  ),
  http.delete(
    '/v1/me/identities/google',
    wrap((state) => {
      const denied = reauth(state);
      if (denied) return denied;
      if (!state.user.has_password)
        return error(409, 'last_login_method', '最後のログイン方法は解除できません');
      state.user.identities = [];
      return new HttpResponse(null, { status: 204 });
    }),
  ),
  http.get(
    '/v1/me/sessions',
    wrap(
      (state) =>
        auth(state) ??
        HttpResponse.json({
          items: [
            {
              id: id(40),
              device_label: '模擬ブラウザ',
              last_seen_at: now(),
              country: null,
              current: true,
            },
          ],
        }),
    ),
  ),
  http.delete('/v1/me/sessions/:id', async ({ request, params }) => {
    const denied = guard(request) ?? featureError(request);
    if (denied) return denied;
    const state = await readState();
    const blocked = auth(state);
    if (blocked) return blocked;
    if (params.id !== id(40)) return error(404, 'not_found', '見つかりません');
    state.logged = false;
    save(state);
    return new HttpResponse(null, { status: 204 });
  }),
  http.post(
    '/v1/me/sessions/revoke-others',
    wrap((state) => auth(state) ?? new HttpResponse(null, { status: 204 })),
  ),
  http.post(
    '/v1/me/delete',
    wrap((state) => {
      const denied = reauth(state);
      if (denied) return denied;
      state.user.status = 'delete_pending';
      state.user.purge_at = time(30 * 86400000);
      return HttpResponse.json(
        { status: state.user.status, purge_at: state.user.purge_at },
        { status: 202 },
      );
    }),
  ),
  http.post(
    '/v1/me/delete/cancel',
    wrap((state) => {
      const denied = auth(state);
      if (denied) return denied;
      if (state.user.status !== 'delete_pending')
        return error(409, 'not_pending', '削除予約がありません');
      state.user.status = 'active';
      state.user.purge_at = null;
      return userJson(state);
    }),
  ),
  http.post(
    '/v1/me/consents',
    wrap(async (state, { request }) => {
      const denied = auth(state);
      if (denied) return denied;
      const b = (await request.json()) as { document_ids: string[] };
      state.user.consent_required = state.user.consent_required.filter(
        (kind) =>
          !legal.some((doc) => doc.kind === kind && b.document_ids.includes(doc.document_id)),
      );
      return userJson(state);
    }),
  ),
];
