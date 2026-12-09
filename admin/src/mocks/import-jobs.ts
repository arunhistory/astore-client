import { HttpResponse } from 'msw';
import { endpoint, missing, invalid } from './http';
import { newRelease, now } from './data';
import type { State, MockImport } from './data';
import type { ImportJob, Platform } from '../lib/types';

export function queueImport(
  state: State,
  appId: string,
  source: 'github' | 'upload',
  platform: Platform,
  version: string,
  tag: string | null,
  filename: string,
  changelog: string,
  failure: string | null,
) {
  if (
    state.imports.some(
      ({ job }) =>
        job.app_id === appId &&
        tag !== null &&
        job.github_tag === tag &&
        (job.status === 'queued' || job.status === 'running'),
    )
  ) {
    return HttpResponse.json(
      {
        error: { code: 'already_importing', message: '取込中です', retry_after: null },
      },
      { status: 409 },
    );
  }
  const job: ImportJob = {
    id: crypto.randomUUID(),
    app_id: appId,
    source,
    github_tag: tag,
    status: 'queued',
    step: 'queued',
    error: null,
    release_ids: [],
    created_at: now(),
    finished_at: null,
  };
  state.imports.push({ job, platform, version, filename, changelog, failure });
  return HttpResponse.json(job, { status: 202 });
}

function advance(state: State, item: MockImport) {
  const job = item.job;
  if (job.status === 'queued') {
    job.status = 'running';
    job.step = 'verify';
  } else if (job.status === 'running') {
    job.finished_at = now();
    const existing = state.releases.find(
      (row) =>
        row.app_id === job.app_id &&
        row.platform === item.platform &&
        (row.version_name === item.version ||
          (job.github_tag !== null && row.github_tag === job.github_tag)),
    );
    const failure =
      item.failure ??
      (existing && existing.state !== 'rejected' ? '版番号または取込状態が衝突しました' : null);
    if (failure) {
      job.status = 'failed';
      job.error = failure;
      return;
    }
    const row = newRelease(job.app_id, item.platform, item.version, Date.now());
    if (existing) row.id = existing.id;
    row.github_tag = job.github_tag;
    row.changelog = item.changelog;
    row.state = 'verified';
    row.import_job = { status: 'done', step: 'verified', error: null };
    row.files = [
      {
        id: crypto.randomUUID(),
        filename: item.filename,
        size_bytes: 12,
        sha256: '0'.repeat(64),
        status: 'present',
      },
    ];
    if (existing) {
      state.releases = state.releases.map((release) => (release.id === row.id ? row : release));
    } else {
      state.releases.push(row);
    }
    job.release_ids = [row.id];
    job.status = 'done';
    job.step = 'verified';
  }
}

export const importJobHandlers = [
  endpoint('get', '/import-jobs/:id', (state, { params }) => {
    const item = state.imports.find(({ job }) => job.id === params.id);
    if (!item) return missing();
    advance(state, item);
    return HttpResponse.json(item.job);
  }),
  endpoint('get', '/apps/:id/import-jobs', (state, { params, request }) => {
    if (!state.apps.some((app) => app.id === params.id)) return missing();
    if (new URL(request.url).searchParams.get('status') !== 'failed') return invalid();
    return HttpResponse.json({
      items: state.imports
        .map(({ job }) => job)
        .filter((job) => job.app_id === params.id && job.status === 'failed')
        .sort((a, b) => b.created_at.localeCompare(a.created_at))
        .slice(0, 20),
    });
  }),
];
