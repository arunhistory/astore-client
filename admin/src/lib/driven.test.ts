import { expect, it } from 'vitest';
import { payload, type Section } from './driven';

it('WP4G-V05 全区画と位置を送る', () => {
  const section = (id: string, position: number): Section => ({
    id,
    position,
    kind: 'featured',
    title: id,
    params: { limit: 5 },
    platform: 'all',
    enabled: true,
    starts_at: null,
    ends_at: null,
  });
  const first = section('a', 0);
  const second = { ...section('b', 1), enabled: false };
  expect(payload([second, first])).toEqual({
    items: [
      { ...second, position: 0 },
      { ...first, position: 1 },
    ],
  });
});
