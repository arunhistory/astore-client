import { http, HttpResponse } from 'msw';
import { ensureCsrf, error } from './http';
import type { PublicConfig } from '../lib/features';

export function mockConfig(): PublicConfig {
  const disabled =
    typeof sessionStorage !== 'undefined' &&
    sessionStorage.getItem('astore-preview-ip-mode') === 'true';
  return {
    store_name: 'PenACE.oc',
    host: disabled ? '153.115.12.103' : 'store.example.test',
    signup_enabled: !disabled,
    google_login_enabled: !disabled,
    mail_enabled: !disabled,
  };
}
export const configHandlers = [
  http.get('/v1/config', () => {
    ensureCsrf();
    return HttpResponse.json(mockConfig());
  }),
];
export function featureError(request: Request) {
  const config = mockConfig();
  const path = new URL(request.url).pathname;
  if (!config.signup_enabled && path === '/v1/auth/signup') {
    return error(403, 'signup_closed', 'ただいま新規登録を受け付けていません');
  }
  if (
    !config.google_login_enabled &&
    (path.startsWith('/v1/auth/google/') || path === '/v1/me/identities/google/link')
  ) {
    return error(404, 'not_found', '見つかりません');
  }
  if (
    !config.mail_enabled &&
    [
      '/v1/me/reauth',
      '/v1/me/reauth/verify',
      '/v1/auth/login/verify',
      '/v1/auth/verify-email',
      '/v1/auth/resend-verification',
      '/v1/auth/password-reset/request',
      '/v1/auth/password-reset/confirm',
      '/v1/me/email',
      '/v1/me/email/confirm',
    ].includes(path)
  ) {
    return error(503, 'mail_unavailable', 'メール機能は現在利用できません');
  }
}
