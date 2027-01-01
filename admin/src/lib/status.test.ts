import { expect, it } from 'vitest';
import { statusColors } from './status';
it('WP5D-U01 imported・verified', () => {
  expect(statusColors('imported')).toEqual(['--c-field', '--c-ink-2']);
  expect(statusColors('verified')).toEqual(['--c-field', '--c-ink-2']);
});
it('WP5D-U02 testing', () =>
  expect(statusColors('testing')).toEqual(['--c-primary-soft', '--c-primary-strong']));
it('WP5D-U03 rolling', () => expect(statusColors('rolling')).toEqual(['--c-warn-bg', '--c-warn']));
it('WP5D-U04 live', () => expect(statusColors('live')).toEqual(['--c-success-bg', '--c-success']));
it('WP5D-U05 halted・rejected', () => {
  expect(statusColors('halted')).toEqual(['--c-danger-bg', '--c-danger']);
  expect(statusColors('rejected')).toEqual(['--c-danger-bg', '--c-danger']);
});
it('WP5D-U06 superseded', () =>
  expect(statusColors('superseded')).toEqual(['--c-field', '--c-muted']));
it('0時台も時を省かない', async () => {
  const { timeLabel } = await import('./format');
  expect(timeLabel('2026-12-31T15:21:00Z')).toBe('1月1日 0:21');
  expect(timeLabel('2026-12-31T00:05:00Z')).toBe('12月31日 9:05');
});
