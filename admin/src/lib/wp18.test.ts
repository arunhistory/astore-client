import { it, expect } from 'vitest';
import { countLabel, topPath, seriesPath, statsPath } from './demographics';
it('WP18W08 nullはダッシュ、ゼロは0', () => {
  expect(countLabel(null)).toBe('—');
  expect(countLabel(0)).toBe('0');
  const filter = { from: '2026-12-01', to: '2026-12-12', app_id: 'app' };
  const cell = { age_band: '18_24', gender: 'female', count: null };
  for (const path of [statsPath(filter), topPath(filter, cell), seriesPath(filter, 'week', cell)]) {
    expect(new URL(path, 'https://example.test').searchParams.has('metric')).toBe(false);
  }
  expect(new URL(topPath(filter, cell), 'https://example.test').searchParams.has('app_id')).toBe(
    false,
  );
});
