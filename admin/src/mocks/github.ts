import { HttpResponse } from 'msw';
import { endpoint, conflict } from './http';
import type { GitHubStatus } from '../lib/github';
import type { State } from './data';
export function githubFixture(mode: string): GitHubStatus {
  if (mode === 'unconfigured') {
    return { app: null, installations: [], repos: [], hook_url_ok: false };
  }
  return {
    app: { slug: 'astore-fixture', app_id: 1, created_at: '2026-12-10T00:00:00Z' },
    installations: [{ installation_id: 1, account: 'fixture', suspended: false }],
    repos: [{ full_name: 'fixture/kingdom', private: false }],
    hook_url_ok: mode !== 'warning',
  };
}
function status(state: State) {
  state.github ??= githubFixture(sessionStorage.getItem('astore-github-fixture') ?? 'unconfigured');
  return state.github;
}
export const githubHandlers = [
  endpoint('get', '/github', (state) => HttpResponse.json(status(state))),
  endpoint('post', '/github/manifest', (state) => {
    if (status(state).app) return conflict();
    // 模擬画面では実際のGitHub Appを作らない。
    return HttpResponse.json({
      start_url: 'https://example.test/v1/github/manifest-start?state=' + 'a'.repeat(43),
    });
  }, { dangerous: true }),
  endpoint('post', '/github/sync', (state) => HttpResponse.json(status(state))),
];
