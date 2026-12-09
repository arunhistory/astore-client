import { it, expect, vi } from 'vitest';
import { validSlug } from './model';
import { api, csrfToken, releasePath, rollbackPath, rollbackBody, segment } from './api';
it('WP5-X01 利用者APIへのパス逸脱を拒否', async () => {
  const f = vi.fn();
  await expect(api('/admin/v1/../../v1/me', 'GET', undefined, f)).rejects.toThrow();
  expect(f).not.toHaveBeenCalled();
});
it('WP5-X02 管理用CSRF Cookieを使用', () => {
  expect(csrfToken('__Host-astore_csrf=a; __Host-astore_admin_csrf=b')).toBe('b');
});
it('WP5-X03 IDのパス注入を拒否', () => expect(() => segment('../users')).toThrow());
it('WP5-X04 テスト配信開始のパス', () =>
  expect(releasePath('test', 'start_testing')).toBe('/admin/v1/releases/test/start-testing'));
it('WP5-X05 戻すのパスとOS', () => {
  expect(rollbackPath('test')).toBe('/admin/v1/apps/test/rollback');
  expect(rollbackBody('android')).toEqual({ platform: 'android' });
});

it('WP5-X06 正しいslug', () => expect(validSlug('kingdom30-v2')).toBe(true));
it('WP5-X07 大文字と記号を含むslug', () => expect(validSlug('Game!')).toBe(false));
it('WP5-X08 長すぎるslug', () => expect(validSlug('a'.repeat(42))).toBe(false));
