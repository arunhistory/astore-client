import { expect, it } from 'vitest';
import { browserDevice, mobileRedirect } from './store-app';

it('WP4E-U01 Android', () => expect(browserDevice('Linux; Android 15')).toBe('android'));
it('WP4E-U02 iPhone', () => expect(browserDevice('iPhone; CPU iPhone OS')).toBe('iphone'));
it('WP4E-U03 iPad', () => {
  expect(browserDevice('iPad; CPU OS')).toBe('iphone');
  expect(browserDevice('Macintosh; Intel Mac OS X')).toBe('pc');
});
it('WP4E-U04 Windows', () => expect(browserDevice('Windows NT')).toBe('pc'));
it('WP4E-U05 verifyは除外', () => expect(mobileRedirect('/verify', 'android')).toBe(false));
it('WP4E-U06 アプリ詳細は案内へ', () => expect(mobileRedirect('/apps/x', 'android')).toBe(true));

// §12.7: アカウント配下はスマホでも開き、似た別パスは除外しない。
it('アカウント設定のスマホ除外', () => {
  for (const device of ['android', 'iphone'] as const) {
    expect(mobileRedirect('/account', device)).toBe(false);
    expect(mobileRedirect('/account/email/confirm', device)).toBe(false);
    expect(mobileRedirect('/account-other', device)).toBe(true);
  }
});
