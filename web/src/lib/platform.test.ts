import { expect, it } from 'vitest';
import { factorDigits, launcherStore, openProduct, resetFactor } from './platform';

const store_url = 'https://apps.microsoft.com/detail/9EXAMPLE';
it('Windows の配信前は入手リンクを出さない', () => {
  expect(launcherStore({ published: false, store_url })).toBeNull();
  expect(launcherStore()).toBeNull();
});
it('Windows は Microsoft Store の製品ページだけ開く', () => {
  expect(launcherStore({ published: true, store_url })).toBe(store_url);
  for (const bad of [
    'https://apps.microsoft.com.evil.test/detail/X',
    'https://apps.microsoft.com@evil.test/detail/X',
    'http://apps.microsoft.com/detail/X',
    store_url + '?redirect=https://example.test',
    store_url + '/../x',
  ]) {
    expect(launcherStore({ published: true, store_url: bad })).toBeNull();
  }
});
it('対応する製品のリンクだけを組み立てる', () => {
  expect(openProduct('demo-1')?.android).toBe('/get-app?app=demo-1');
  expect(openProduct('demo-1')?.windows).toBe('penaceoc://app/demo-1');
  expect(openProduct('demo-1')?.intent).toContain('package=com.arunhistory.store;');
  for (const bad of ['', '../app', 'a?code=x', 'a#Intent', 'a;b', 'a/b']) {
    expect(openProduct(bad)).toBeNull();
  }
});
it('メール、認証アプリ、予備のコードを区別する', () => {
  expect(factorDigits('000001', false)).toBe('000001');
  expect(factorDigits('0123-4567', false)).toBeNull();
  expect(factorDigits('0123-4567')).toBe('01234567');
  expect(factorDigits('1234567')).toBeNull();
  expect(resetFactor('')).toEqual({});
  expect(resetFactor('000001')).toEqual({ totp_code: '000001' });
  expect(resetFactor('0123-4567')).toEqual({ recovery_code: '01234567' });
  expect(resetFactor('123456789')).toBeNull();
});
