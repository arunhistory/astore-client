import { expect, it } from 'vitest';
import { featureVisibility, type PublicConfig } from './features';
const disabled: PublicConfig = {
  store_name: 'PenACE.oc',
  host: '153.115.12.103',
  signup_enabled: false,
  google_login_enabled: false,
  mail_enabled: false,
};
it('WP4F-01 登録停止', () => {
  expect(featureVisibility(disabled).signup).toBe(false);
  expect(featureVisibility({ ...disabled, signup_enabled: true }).signup).toBe(true);
});
it('WP4F-02 Google非表示', () => {
  expect(featureVisibility(disabled).google).toBe(false);
  expect(featureVisibility({ ...disabled, google_login_enabled: true }).google).toBe(true);
});
it('WP4F-03 メール再送を案内に変更', () => {
  expect(featureVisibility(disabled).resend).toBe(false);
  expect(featureVisibility({ ...disabled, mail_enabled: true }).resend).toBe(true);
});
