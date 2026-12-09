import { describe, it, expect } from 'vitest';
import { buttonState, detectOS, validPassword, validEmail, validName } from './model';

const base = { loggedIn: true, owned: false, free: true, available: true, supported: true };
describe('取得ボタン', () => {
  it.each([
    ['WP4-U12', { loggedIn: false }, 'login'],
    ['WP4-U13', {}, 'acquire'],
    ['WP4-U14', { free: false }, 'paid'],
    ['WP4-U15', { owned: true }, 'download'],
    ['WP4-U16', { supported: false }, 'unsupported'],
    ['WP4-U17', { available: false }, 'halted'],
    ['WP4-U18', { supported: false, owned: true }, 'unsupported'],
  ] as const)('%s', (id, patch, expected) => {
    expect(buttonState({ ...base, ...patch }), id).toBe(expected);
  });
});
it.each([
  ['WP4-U19', 'Android', 'android'],
  ['WP4-U20', 'Windows NT', 'windows'],
  ['WP4-U21', 'Macintosh', 'mac'],
  ['WP4-U22', 'iPhone', 'iphone'],
  ['WP4-U23', 'Linux', 'unknown'],
] as const)('%s', (id, ua, os) => {
  expect(detectOS(ua), id).toBe(os);
});
it.each([
  ['WP4-U24', 9, false],
  ['WP4-U25', 10, true],
  ['WP4-U26', 128, true],
  ['WP4-U27', 129, false],
] as const)('%s', (id, n, result) => {
  expect(validPassword('a'.repeat(n)), id).toBe(result);
});
it('WP4-U28 正しいメール', () => expect(validEmail('a@example.test')).toBe(true));
it('WP4-U29 不正メール', () => expect(validEmail('abc')).toBe(false));
it('WP4-U30 表示名境界', () => {
  expect(validName('')).toBe(false);
  expect(validName('a'.repeat(41))).toBe(false);
  expect(validName('a')).toBe(true);
  expect(validName('a'.repeat(40))).toBe(true);
});
