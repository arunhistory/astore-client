<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { releasePath, rollbackPath, segment } from '$lib/api';
  import { label } from '$lib/labels';
  import { actionNames } from '$lib/model';
  import ReleasePanel from '$lib/ReleasePanel.svelte';
  import type {
    AdminRelease,
    ImportJob,
    ReleaseAction,
    Platform,
    RollbackCandidate,
  } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let result = data.result;
  let github = data.github.items;
  let imports: ImportJob[] = [];
  let failedImports = data.failedImports;
  let polling = false;
  let mounted = false;
  let error = '';
  let message = '';
  let busy = false;
  let confirmation: (() => Promise<void>) | null = null;
  let confirmationLabel = '';
  let approval = false;
  let completeAfterApproval = false;
  let completeConfirmation = false;
  let dialog: HTMLDialogElement;
  let tag = '';
  let files: FileList;
  let platform: Platform = 'android';
  let versionName = '';
  let changelog = '';
  const root = '/admin/v1/apps/' + data.id;
  async function reload() {
    result = await request<{
      items: AdminRelease[];
      rollback_candidate: Partial<Record<Platform, RollbackCandidate | null>>;
    }>(root + '/releases');
  }
  async function reloadFailed() {
    failedImports = (await request<{ items: ImportJob[] }>(root + '/import-jobs?status=failed'))
      .items;
  }
  function track(job: ImportJob) {
    if (job.app_id !== data.id) throw Error('取込対象が不正です');
    imports = [...imports.filter((row) => row.id !== job.id), job];
  }
  async function run(fn: () => Promise<void>) {
    if (busy || polling) return;
    busy = true;
    error = '';
    message = '';
    try {
      await fn();
      await reload();
      await reloadFailed();
      github = (await request<typeof data.github>(root + '/github-releases')).items;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function confirm(label: string, fn: () => Promise<void>) {
    approval = false;
    completeAfterApproval = false;
    completeConfirmation = false;
    confirmationLabel = label;
    confirmation = fn;
    dialog.showModal();
  }
  function execute(id: string, action: ReleaseAction) {
    const row = result.items.find((r) => r.id === id);
    if (!row?.actions.includes(action) || action === 'rollback') return;
    if (action === 'complete' && row.state !== 'rolling') return;
    const op = async () => {
      const updated = await request<AdminRelease>(releasePath(id, action), 'POST');
      if (action === 'approve' && completeAfterApproval && updated.state === 'rolling') {
        // 承認が成功した後にだけ完了を呼ぶ。失敗時は承認を再実行しない。
        result = {
          ...result,
          items: result.items.map((item) => (item.id === updated.id ? updated : item)),
        };
        try {
          await request(releasePath(id, 'complete'), 'POST');
        } catch (e) {
          // 承認済みの状態を残し、次回は完了操作だけをやり直せるようにする。
          message = '本番承認済みです。全員公開は完了していません。';
          throw e;
        }
      }
      message = '操作を実行しました';
    };
    if (['approve', 'halt', 'complete'].includes(action)) {
      confirm(actionNames[action], op);
      approval = action === 'approve' && row.state !== 'superseded';
      completeConfirmation = action === 'complete';
    } else void run(op);
  }
  function rollback(platform: Platform) {
    if (!result.rollback_candidate[platform]) return;
    confirm('戻す', async () => {
      const value = await request<{ target: AdminRelease; immediate: boolean }>(
        rollbackPath(data.id),
        'POST',
        { platform },
      );
      message = value.immediate ? '旧版へ戻しました' : '旧版の再取込を開始しました';
    });
  }
  async function upload() {
    const file = files?.[0];
    if (!file) return;
    const body = new FormData();
    body.set('file', file);
    body.set('platform', platform);
    body.set('version_name', versionName);
    body.set('changelog', changelog);
    track(await request<ImportJob>(root + '/releases/upload', 'POST', body));
  }
  onMount(() => {
    mounted = true;
    const timer = setInterval(async () => {
      if (busy || polling || !mounted) return;
      polling = true;
      try {
        for (const job of imports.filter(
          (row) => row.status === 'queued' || row.status === 'running',
        )) {
          const next = await request<ImportJob>('/admin/v1/import-jobs/' + segment(job.id));
          if (!mounted) return;
          if (next.id !== job.id || next.app_id !== data.id) throw Error('取込対象が不正です');
          if (next.status === 'done' || next.status === 'failed') {
            // 一覧更新が失敗した場合は次回のポーリングでも再取得する。
            await reload();
            await reloadFailed();
            github = (await request<typeof data.github>(root + '/github-releases')).items;
            if (!mounted) return;
          }
          track(next);
        }
        // 旧版の復元は既存のリリース取得経路を維持する。
        for (const row of result.items.filter(
          (r) => r.import_job?.status === 'queued' || r.import_job?.status === 'running',
        )) {
          const next = await request<AdminRelease>('/admin/v1/releases/' + segment(row.id));
          if (!mounted) return;
          result = { ...result, items: result.items.map((r) => (r.id === next.id ? next : r)) };
        }
      } catch (e) {
        if (mounted) error = errorMessage(e);
      } finally {
        polling = false;
      }
    }, 3000);
    return () => {
      mounted = false;
      clearInterval(timer);
    };
  });
</script>

<h1>リリース管理</h1>
<p>{data.app.name}</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<section aria-label="取込状況">
  <h2>取込状況</h2>
  {#each imports as job (job.id)}
    <p role="status">
      {job.github_tag ?? '手動アップロード'}：{label(job.status)} / {job.step ?? ''}
    </p>
    {#if job.error}<p role="alert">{job.error}</p>{/if}
  {/each}
</section>
<section aria-label="失敗した取込">
  <h2>失敗した取込（最新20件）</h2>
  {#each failedImports as job (job.id)}
    <p>{job.github_tag ?? '手動アップロード'}：{job.error ?? '取込失敗'}</p>
  {:else}
    <p>失敗した取込はありません</p>
  {/each}
</section>
<ReleasePanel
  releases={result.items}
  candidates={result.rollback_candidate}
  busy={busy || polling}
  {execute}
  {rollback}
  edit={(id, body) =>
    run(async () => {
      await request('/admin/v1/releases/' + id, 'PATCH', { changelog: body });
    })}
/>
<dialog bind:this={dialog} aria-label="操作確認" on:cancel={() => (confirmation = null)}>
  <h2>{confirmationLabel}の確認</h2>
  <p>
    {completeConfirmation
      ? 'この版を今すぐ全員に配ります'
      : '対象リリースの操作を実行します。'}
  </p>
  {#if approval}
    <label>
      <input type="checkbox" bind:checked={completeAfterApproval} />
      承認後すぐ全員に公開する
    </label>
  {/if}
  <button
    disabled={busy || polling || !confirmation}
    on:click={() => {
      const fn = confirmation;
      confirmation = null;
      dialog.close();
      if (fn) void run(fn);
    }}>実行</button
  >
  <button
    on:click={() => {
      confirmation = null;
      dialog.close();
    }}>取消</button
  >
</dialog>
<form
  on:submit|preventDefault={() =>
    run(async () => {
      track(await request<ImportJob>(root + '/releases/import', 'POST', { tag }));
    })}
>
  <h2>GitHub取込</h2>
  <label
    >タグ<select bind:value={tag}
      ><option value="">選択</option>{#each github as release (release.id)}<option
          value={release.tag}
          disabled={release.imported}>{release.tag} / {release.name}</option
        >{/each}</select
    ></label
  >
  <button disabled={busy || polling || !tag}>取込</button>
</form>
<form on:submit|preventDefault={() => run(upload)}>
  <h2>手動アップロード</h2>
  <label>ファイル<input type="file" bind:files required /></label>
  <label
    >OS<select bind:value={platform}
      ><option value="android">Android</option><option value="windows">Windows</option></select
    ></label
  >
  <label>版番号<input bind:value={versionName} required /></label>
  <label>更新履歴<textarea bind:value={changelog}></textarea></label>
  <button disabled={busy || polling}>アップロード</button>
</form>

<style>
  dialog {
    max-width: min(420px, 95vw);
    border: 1px solid var(--c-line-strong);
    border-radius: 12px;
  }
  dialog::backdrop {
    background: color-mix(in srgb, var(--c-ink) 55%, transparent);
  }
</style>
