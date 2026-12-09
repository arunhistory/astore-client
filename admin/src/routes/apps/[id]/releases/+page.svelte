<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { releasePath, rollbackPath } from '$lib/api';
  import { actionNames } from '$lib/model';
  import ReleasePanel from '$lib/ReleasePanel.svelte';
  import type { AdminRelease, ReleaseAction, Platform, RollbackCandidate } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let result = data.result;
  let github = data.github.items;
  let error = '';
  let message = '';
  let busy = false;
  let confirmation: (() => Promise<void>) | null = null;
  let confirmationLabel = '';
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
  async function run(fn: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await fn();
      await reload();
      github = (await request<typeof data.github>(root + '/github-releases')).items;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function confirm(label: string, fn: () => Promise<void>) {
    confirmationLabel = label;
    confirmation = fn;
    dialog.showModal();
  }
  function execute(id: string, action: ReleaseAction) {
    const row = result.items.find((r) => r.id === id);
    if (!row?.actions.includes(action) || action === 'rollback') return;
    const op = async () => {
      await request(releasePath(id, action), 'POST');
      message = '操作を実行しました';
    };
    if (['approve', 'halt'].includes(action)) confirm(actionNames[action], op);
    else void run(op);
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
    await request(root + '/releases/upload', 'POST', body);
  }
  onMount(() => {
    const timer = setInterval(async () => {
      const importing = result.items.filter(
        (r) =>
          r.state === 'imported' ||
          r.import_job?.status === 'queued' ||
          r.import_job?.status === 'running',
      );
      if (busy || !importing.length) return;
      for (const row of importing) {
        try {
          const next = await request<AdminRelease>('/admin/v1/releases/' + row.id);
          result = { ...result, items: result.items.map((r) => (r.id === next.id ? next : r)) };
        } catch (e) {
          error = errorMessage(e);
        }
      }
    }, 3000);
    return () => clearInterval(timer);
  });
</script>

<h1>リリース管理</h1>
<p>{data.app.name}</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<ReleasePanel
  releases={result.items}
  candidates={result.rollback_candidate}
  {busy}
  {execute}
  {rollback}
  edit={(id, body) =>
    run(async () => {
      await request('/admin/v1/releases/' + id, 'PATCH', { changelog: body });
    })}
/>
<dialog bind:this={dialog} aria-label="操作確認" on:cancel={() => (confirmation = null)}>
  <h2>{confirmationLabel}の確認</h2>
  <p>対象リリースの操作を実行します。</p>
  <button
    disabled={busy || !confirmation}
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
      await request(root + '/releases/import', 'POST', { tag });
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
  <button disabled={busy || !tag}>取込</button>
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
  <button disabled={busy}>アップロード</button>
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

