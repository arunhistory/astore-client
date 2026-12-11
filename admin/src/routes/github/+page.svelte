<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { githubState, installationURL, manifestURL } from '$lib/github';
  import type { GitHubStatus } from '$lib/github';
  import type { PageData } from './$types';
  export let data: PageData;
  let status = data.result;
  let start = '';
  let busy = false;
  let error = '';
  let message = '';
  let confirmDisconnect = false;
  $: mode = githubState(status);
  async function run(action: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await action();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function create() {
    await run(async () => {
      const result = await request<{ start_url: string }>('/admin/v1/github/manifest', 'POST');
      start = manifestURL(result.start_url);
      // 本番の専用管理アプリはこの遷移だけをCustom Tabへ渡す。
      // 模擬環境はGitHubに実際の作成操作を送らない。
      if (import.meta.env.MODE !== 'mock') location.assign(start);
    });
  }
  async function sync() {
    await run(async () => {
      status = await request<GitHubStatus>('/admin/v1/github/sync', 'POST');
    });
  }
  async function disconnect() {
    if (!confirmDisconnect) return;
    await run(async () => {
      const result = await request<{ slug: string; message: string }>(
        '/admin/v1/github/disconnect',
        'POST',
      );
      status = { app: null, installations: [], repos: [], hook_url_ok: false };
      start = '';
      confirmDisconnect = false;
      message = result.message;
    });
  }
  onMount(() => {
    function refresh() {
      if (document.visibilityState === 'visible') {
        void run(async () => {
          status = await request<GitHubStatus>('/admin/v1/github');
          if (status.app) start = '';
        });
      }
    }
    document.addEventListener('visibilitychange', refresh);
    return () => document.removeEventListener('visibilitychange', refresh);
  });
</script>

<h1>GitHub 連携</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if mode === 'unconfigured'}
  <p>GitHub App は未作成です。</p>
  <button disabled={busy} on:click={create}>GitHub App を作る</button>
  {#if start}
    <p>10分以内にGitHubで作成してください。</p>
    {#if import.meta.env.MODE !== 'mock'}
      <a href={start} rel="noreferrer">GitHub へ進む</a>
    {:else}<p>確認用：GitHub への遷移は行いません。</p>{/if}
  {/if}
{:else if status.app}
  <p>GitHub App 作成済み：{status.app.slug}</p>
  {#if mode === 'warning'}
    <p role="alert">hook URL が現在のホストと一致していません。</p>
  {/if}
  <p>ホスト変更後はGitHubのApp設定で redirect_url と setup_url を修正してください。</p>
  {#if import.meta.env.MODE !== 'mock'}
    <a href={installationURL(status.app.slug)} rel="noreferrer">リポジトリに入れる</a>
  {:else}<button type="button" disabled>リポジトリに入れる（模擬）</button>{/if}
  <button disabled={busy} on:click={sync}>一覧を更新</button>
  {#if confirmDisconnect}
    <p>
      連携を外すと、このストアからGitHubの取込ができなくなります。配信済みのファイルは残ります。
    </p>
    <button disabled={busy} on:click={disconnect}>連携を外す（確定）</button>
    <button disabled={busy} on:click={() => (confirmDisconnect = false)}>キャンセル</button>
  {:else}
    <button disabled={busy} on:click={() => (confirmDisconnect = true)}>連携を外す</button>
  {/if}
  <h2>導入先</h2>
  {#each status.installations as installation (installation.installation_id)}
    <p>{installation.account} / {installation.suspended ? '停止中' : '有効'}</p>
  {/each}
  <h2>リポジトリ</h2>
  {#each status.repos as repo (repo.full_name)}
    <p>{repo.full_name} / {repo.private ? '非公開' : '公開'}</p>
  {/each}
{/if}
