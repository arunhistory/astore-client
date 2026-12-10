import type { Dashboard, ServerStatus } from '../lib/types';

export const mockToday: Dashboard['today'] = {
  acquires: 38,
  downloads: 67,
  busy: 3,
  signups: 4,
};

// 5分刻みの時系列。24時間と7日で同じ時刻の値が一致するよう時刻から計算する。
export function mockServerStatus(count: number, clock = Date.now()): ServerStatus {
  const interval = 300000;
  const latest = Math.floor(clock / interval);
  const series = Array.from({ length: count }, (_, i) => {
    const tick = latest - count + 1 + i;
    const phase = ((tick % 288) + 288) % 288;
    const day = ((Math.floor(tick / 288) % 7) + 7) % 7;
    const wave = (1 + Math.sin((phase / 288) * Math.PI * 2 - Math.PI / 2)) / 2;
    const jitter = ((tick % 11) + 11) % 11;
    return {
      at: new Date(tick * interval).toISOString(),
      load1: Math.round((0.24 + wave * 0.94 + day * 0.05 + jitter * 0.012) * 100) / 100,
      mem_avail_mb: Math.round(1820 - wave * 290 - day * 34 - jitter * 4),
      disk_free_pct: Math.round((78 - day * 0.8 - (phase / 288) * 0.4) * 10) / 10,
      dl_active: 1 + Math.floor(wave * 5) + (jitter % 2),
      dl_busy: jitter % 7 === 0 ? 2 : 1,
      api_req: Math.round(32 + wave * 145 + day * 9 + jitter * 3),
      api_5xx: 1 + (jitter % 4 === 0 ? 1 : 0),
    };
  });
  const last = series[series.length - 1];
  return {
    now: {
      load1: last.load1,
      mem_avail_mb: last.mem_avail_mb,
      swap_used_mb: 96,
      disk_free_pct: last.disk_free_pct,
      dl_active: last.dl_active,
      dl_slots: 12,
    },
    series,
    backup: { last_success_at: new Date(clock - 3600000).toISOString(), last_error: null },
    cert_expires_at: new Date(clock + 30 * 86400000).toISOString(),
  };
}
