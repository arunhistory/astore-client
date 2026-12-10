import { afterEach, expect, it, vi } from 'vitest';
import { read } from './data';
import { mockServerStatus, mockToday } from './metrics';

afterEach(() => vi.unstubAllGlobals());

it('管理側の初期模擬データは指定件数を満たす', () => {
  vi.stubGlobal('sessionStorage', { getItem: () => null });
  const state = read();
  expect(state.users).toHaveLength(15);
  expect(state.tickets).toHaveLength(10);
  expect(state.audit).toHaveLength(30);
  expect(state.events).toHaveLength(8);
  expect(state.notices).toHaveLength(8);
  expect(state.faqs).toHaveLength(12);
  expect(state.legal).toHaveLength(5);
  expect(new Set(state.tickets.map((t) => t.status)).size).toBe(3);
  expect(new Set(state.tickets.map((t) => t.category)).size).toBe(5);
  expect(new Set(state.users.map((u) => u.id)).size).toBe(15);
  expect(state.tickets.every((t) => state.users.some((u) => u.id === t.user_id))).toBe(true);
});

it('ダッシュボードと7日間の計測値が正数で変化する', () => {
  const clock = Date.UTC(2026, 11, 10);
  const week = mockServerStatus(2016, clock);
  const day = mockServerStatus(288, clock);
  expect(Object.values(mockToday).every((v) => v > 0)).toBe(true);
  expect(week.series).toHaveLength(2016);
  expect(day.series).toEqual(week.series.slice(-288));
  expect(Object.values(week.now).every((v) => v > 0)).toBe(true);
  expect(new Set(week.series.map((p) => p.api_req)).size).toBeGreaterThan(1);
  expect(week.series.every((p) => p.dl_active <= week.now.dl_slots)).toBe(true);
  expect(Date.parse(week.series[1].at) - Date.parse(week.series[0].at)).toBe(300000);
});
