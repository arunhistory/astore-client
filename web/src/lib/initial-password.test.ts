import { it, expect } from 'vitest';
import { initialProblem, newEmail } from './initial-password';
it('最初のパスワード変更：足りない所を順に案内する', () => {
  expect(initialProblem('short', 'short')).toContain('10〜128');
  expect(initialProblem('long-enough-pass', '')).toContain('もう一度');
  expect(initialProblem('long-enough-pass', 'long-enough-pas5')).toContain('違います');
  expect(initialProblem('long-enough-pass', 'long-enough-pass')).toBe('');
});
it('最初のパスワード変更：同じメールと空欄は申し込まない', () => {
  expect(newEmail(' ', 'a@example.test')).toBeUndefined();
  expect(newEmail('A@example.test', 'a@example.test')).toBeUndefined();
  expect(newEmail(' b@example.test ', 'a@example.test')).toBe('b@example.test');
});
