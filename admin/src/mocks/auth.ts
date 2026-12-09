import { HttpResponse } from 'msw';
import { endpoint, error } from './http';
import { anonymous, id, future, audit } from './data';

export const authHandlers = [
  endpoint('get', '/session', (state) => HttpResponse.json(state.session), { public: true }),
  endpoint(
    'post',
    '/login',
    async (state, { request }) => {
      const b = (await request.json()) as { email: string; password: string; totp: string };
      if (b.email !== 'mock@example.test' || b.password !== 'fixture-only-pass') {
        return error(401, 'invalid_credentials', 'ログインに失敗しました');
      }
      if (b.totp !== '123456') return error(401, 'invalid_totp', 'TOTPが不正です');
      state.session = {
        authenticated: true,
        admin: { id: id(90), email: b.email },
        totp_fresh_until: future(300000),
      };
      audit(state, 'login', null);
      return HttpResponse.json(state.session);
    },
    { public: true },
  ),
  endpoint('post', '/logout', (state) => {
    state.session = anonymous;
    return new HttpResponse(null, { status: 204 });
  }),
  endpoint('post', '/totp/confirm', async (state, { request }) => {
    const b = (await request.json()) as { code: string };
    if (b.code !== '123456') return error(401, 'invalid_totp', 'TOTPが不正です');
    const totp_fresh_until = future(300000);
    state.session.totp_fresh_until = totp_fresh_until;
    return HttpResponse.json({ totp_fresh_until });
  }),
];
