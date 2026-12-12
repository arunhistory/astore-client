import { HttpResponse } from 'msw';
import { endpoint, missing, invalid, conflict } from './http';
import { allowedActions, now, future, audit } from './data';
import { importJobHandlers, queueImport } from './import-jobs';
import type { State } from './data';
import type { AdminRelease, Platform, RollbackCandidate, ReleaseAction } from '../lib/types';

function view(r: AdminRelease): AdminRelease {
  return { ...r, actions: allowedActions(r) };
}
function candidate(state: State, appId: string, platform: Platform) {
  return state.releases
    .filter((r) => r.app_id === appId && r.platform === platform && r.state === 'superseded')
    .sort((a, b) => Date.parse(b.live_at ?? '') - Date.parse(a.live_at ?? ''))[0];
}
function promote(state: State, row: AdminRelease) {
  for (const other of state.releases) {
    if (
      other.app_id === row.app_id &&
      other.platform === row.platform &&
      other.state === 'live' &&
      other.id !== row.id
    ) {
      other.state = 'superseded';
      other.rollout_percent = 0;
      other.rollout_next_at = null;
      other.rollout_paused = false;
      other.files_delete_at = future(86400000);
    }
  }
  row.state = 'live';
  row.rollout_percent = 100;
  row.rollout_next_at = null;
  row.rollout_paused = false;
  row.files_delete_at = null;
  row.live_at = now();
  row.import_job = null;
}
function transition(state: State, row: AdminRelease, action: Exclude<ReleaseAction, 'rollback'>) {
  if (!allowedActions(row).includes(action)) return conflict();
  if (action === 'start_testing') row.state = 'testing';
  if (action === 'approve') {
    if (row.state === 'superseded') promote(state, row);
    else {
      if (
        state.releases.some(
          (r) => r.app_id === row.app_id && r.platform === row.platform && r.state === 'rolling',
        )
      )
        return conflict();
      row.state = 'rolling';
      row.rollout_percent = 5;
      row.rollout_paused = false;
      row.rollout_next_at = future(86400000);
    }
  }
  if (action === 'complete') {
    const previous = row.rollout_percent;
    promote(state, row);
    audit(state, 'release.complete', row.id);
    const entry = state.audit.at(-1);
    if (entry) {
      entry.target_type = 'release';
      entry.detail = { version_name: row.version_name, previous_rollout_percent: previous };
    }
    return HttpResponse.json(view(row));
  }
  if (action === 'pause') {
    row.rollout_paused = true;
    row.rollout_next_at = null;
  }
  if (action === 'resume') {
    row.rollout_paused = false;
    row.rollout_next_at = future(86400000);
  }
  audit(state, action, row.id);
  return HttpResponse.json(view(row));
}
function finishImport(row: AdminRelease) {
  if (
    row.state === 'superseded' &&
    row.import_job?.status === 'queued' &&
    row.import_job.step === 'restore'
  ) {
    row.files = row.files.map((file) => ({ ...file, status: 'present' }));
    row.import_job = { status: 'done', step: 'restore', error: null };
    return;
  }
  if (row.state === 'imported' && Date.now() - Date.parse(row.created_at) > 3000) {
    row.state = 'verified';
    row.import_job = { status: 'done', step: 'verified', error: null };
    row.files = [
      {
        id: crypto.randomUUID(),
        filename: 'mock.bin',
        size_bytes: 12,
        sha256: '0'.repeat(64),
        status: 'present',
      },
    ];
  }
}
export const releaseHandlers = [
  ...importJobHandlers,
  endpoint('get', '/apps/:id/releases', (state, { params, request }) => {
    const platform = new URL(request.url).searchParams.get('platform');
    const rows = state.releases.filter(
      (r) => r.app_id === params.id && (!platform || r.platform === platform),
    );
    const candidates: Partial<Record<Platform, RollbackCandidate | null>> = {};
    for (const p of ['android', 'windows'] as const) {
      const row = candidate(state, String(params.id), p);
      candidates[p] = row
        ? {
            release_id: row.id,
            version_name: row.version_name,
            file_present: row.files.length > 0 && row.files.every((f) => f.status === 'present'),
          }
        : null;
    }
    return HttpResponse.json({ items: rows.map(view), rollback_candidate: candidates });
  }),
  endpoint('get', '/apps/:id/github-releases', (state, { params }) => {
    if (!state.apps.some((a) => a.id === params.id)) return missing();
    return HttpResponse.json({
      items: [
        {
          id: 1,
          tag: 'v3.0.0',
          name: '模擬版',
          published_at: now(),
          assets: [{ name: 'mock.apk', size: 12 }],
          imported: state.releases.some((r) => r.app_id === params.id && r.github_tag === 'v3.0.0'),
        },
        {
          id: 2,
          tag: 'v3.0.1',
          name: '模擬失敗版',
          published_at: now(),
          assets: [
            { name: 'mock.apk', size: 12 },
            { name: 'duplicate.apk', size: 12 },
          ],
          imported: false,
        },
      ],
    });
  }),
  endpoint('post', '/apps/:id/releases/import', async (state, { params, request }) => {
    if (!state.apps.some((a) => a.id === params.id)) return missing();
    const b = (await request.json()) as { tag: string };
    if (!b.tag) return invalid();
    const failure = !/^v\d{1,3}\.\d{1,3}\.\d{1,3}$/.test(b.tag)
      ? 'バージョンタグが不正です'
      : b.tag === 'v3.0.1'
        ? 'Android APKが複数あります'
        : null;
    return queueImport(
      state,
      String(params.id),
      'github',
      'android',
      b.tag.slice(1),
      b.tag,
      'mock.apk',
      '',
      failure,
    );
  }),
  endpoint('post', '/apps/:id/releases/upload', async (state, { params, request }) => {
    const data = await request.formData();
    const platform = data.get('platform');
    const name = data.get('version_name');
    if (
      (platform !== 'android' && platform !== 'windows') ||
      typeof name !== 'string' ||
      !name ||
      !(data.get('file') instanceof File)
    )
      return invalid();
    if (!state.apps.some((a) => a.id === params.id)) return missing();
    const file = data.get('file') as File;
    const valid =
      platform === 'android'
        ? file.name.endsWith('.apk')
        : /-windows(?:-x64)?\.zip$|-windows-x64\.exe$/.test(file.name);
    return queueImport(
      state,
      String(params.id),
      'upload',
      platform,
      name,
      null,
      file.name,
      String(data.get('changelog') ?? ''),
      valid && /^\d{1,3}\.\d{1,3}\.\d{1,3}$/.test(name) ? null : '取込ファイルが不正です',
    );
  }),
  endpoint('get', '/releases/:id', (state, { params }) => {
    const row = state.releases.find((r) => r.id === params.id);
    if (!row) return missing();
    finishImport(row);
    return HttpResponse.json(view(row));
  }),
  endpoint('patch', '/releases/:id', async (state, { params, request }) => {
    const row = state.releases.find((r) => r.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as { changelog: string };
    row.changelog = b.changelog;
    return HttpResponse.json(view(row));
  }),
  ...(['start_testing', 'approve', 'pause', 'resume', 'complete'] as const).map((action) =>
    endpoint(
      'post',
      '/releases/:id/' + action.replaceAll('_', '-'),
      (state, { params }) => {
        const row = state.releases.find((r) => r.id === params.id);
        return row ? transition(state, row, action) : missing();
      },
      { dangerous: action === 'approve' || action === 'complete' },
    ),
  ),
  endpoint(
    'post',
    '/releases/:id/halt',
    (state, { params }) => {
      const row = state.releases.find((r) => r.id === params.id);
      if (!row) return missing();
      if (!allowedActions(row).includes('halt')) return conflict();
      row.state = 'halted';
      row.rollout_percent = 0;
      row.rollout_next_at = null;
      const old = candidate(state, row.app_id, row.platform);
      const present = old && old.files.length > 0 && old.files.every((f) => f.status === 'present');
      if (old && present) promote(state, old);
      audit(state, 'halt', row.id);
      return HttpResponse.json({ halted: view(row), now_live: old && present ? view(old) : null });
    },
    { dangerous: true },
  ),
  endpoint(
    'post',
    '/apps/:id/rollback',
    async (state, { params, request }) => {
      const b = (await request.json()) as { platform: Platform };
      const row = candidate(state, String(params.id), b.platform);
      if (!row) return conflict();
      const immediate = row.files.length > 0 && row.files.every((f) => f.status === 'present');
      if (immediate) promote(state, row);
      else {
        row.import_job = { status: 'queued', step: 'restore', error: null };
        // 次の個別取得で再取込完了を模擬する。
      }
      audit(state, 'rollback', row.id);
      return HttpResponse.json({ target: view(row), immediate });
    },
    { dangerous: true },
  ),
];
