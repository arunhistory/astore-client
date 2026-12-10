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
    });
  }
  async function sync() {
    await run(async () => {
      status = await request<GitHubStatus>('/admin/v1/github/sync', 'POST');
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
{#if mode === 'unconfigured'}
  <p>GitHub App は未作成です。</p>
  <button disabled={busy} on:click={create}>GitHub App を作る</button>
  {#if start}
    <p>10分以内にGitHubで作成してください。</p>
    <a href={start} rel="noreferrer noopener" target="_blank">GitHub へ進む</a>
  {/if}
{:else if status.app}
  <p>GitHub App 作成済み：{status.app.slug}</p>
  {#if mode === 'warning'}
    <p role="alert">hook URL が現在のホストと一致していません。</p>
  {/if}
  <p>ホスト変更後はGitHubのApp設定で redirect_url と setup_url を修正してください。</p>
  <a href={installationURL(status.app.slug)} rel="noreferrer noopener" target="_blank">リポジトリに入れる</a>
  <button disabled={busy} on:click={sync}>一覧を更新</button>
  <h2>導入先</h2>
  {#each status.installations as installation (installation.installation_id)}
    <p>{installation.account} / {installation.suspended ? '停止中' : '有効'}</p>
  {/each}
  <h2>リポジトリ</h2>
  {#each status.repos as repo (repo.full_name)}
    <p>{repo.full_name} / {repo.private ? '非公開' : '公開'}</p>
  {/each}
{/if}
