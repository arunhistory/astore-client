import { expect, it } from 'vitest';
import {
  dateLabel,
  timeLabel,
  sizeLabel,
  osLabel,
  ageLabel,
  priceLabel,
  iconColor,
  iconColors,
} from './format';
it('WP4D-U01 JST日付境界', () => expect(dateLabel('2026-11-30T15:30:00Z')).toBe('2026年12月1日'));
it('WP4D-U02 UTC日付', () => expect(dateLabel('2026-12-01T00:00:00Z')).toBe('2026年12月1日'));
it('WP4D-U03 JST時刻', () => expect(timeLabel('2026-12-10T00:00:00Z')).toBe('12月10日 9:00'));
it('WP4D-U04 800000', () => expect(sizeLabel(800000)).toBe('0.8 MB'));
it('WP4D-U05 85000000', () => expect(sizeLabel(85000000)).toBe('85 MB'));
it('WP4D-U06 GB', () => expect(sizeLabel(1200000000)).toBe('1.2 GB'));
it('WP4D-U07 Android', () => expect(osLabel('android')).toBe('Android'));
it('WP4D-U08 Windows', () => expect(osLabel('windows')).toBe('Windows'));
it('WP4D-U09 全年齢', () => expect(ageLabel('all')).toBe('全年齢'));
it('WP4D-U10 12歳以上', () => expect(ageLabel('12')).toBe('12歳以上'));
it('WP4D-U11 無料', () => expect(priceLabel(null)).toBe('無料'));
it('WP4D-U12 価格', () => expect(priceLabel(1200)).toBe('¥1,200'));
it('WP4D-U13 色の決定性', () => expect(iconColor('kingdom30')).toBe(iconColor('kingdom30')));
it('WP4D-U14 6色', () => expect(iconColors).toContain(iconColor('kingdom30')));
it('0時台も時を省かない', async () => {
  const { timeLabel } = await import('./format');
  expect(timeLabel('2026-12-31T15:21:00Z')).toBe('1月1日 0:21');
  expect(timeLabel('2026-12-31T00:05:00Z')).toBe('12月31日 9:05');
});
