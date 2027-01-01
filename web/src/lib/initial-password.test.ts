import { it, expect } from 'vitest';
import { initialProblem } from './initial-password';
it('最初のパスワード変更：足りない所を順に案内する', () => {
  expect(initialProblem('short', 'short')).toContain('10〜128');
  expect(initialProblem('long-enough-pass', '')).toContain('もう一度');
  expect(initialProblem('long-enough-pass', 'long-enough-pas5')).toContain('違います');
  expect(initialProblem('long-enough-pass', 'long-enough-pass')).toBe('');
});
