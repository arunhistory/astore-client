import type { GitHubStatus } from '../lib/github';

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
