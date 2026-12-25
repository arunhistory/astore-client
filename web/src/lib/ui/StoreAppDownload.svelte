<script lang="ts">
  // ストアアプリ（PenACE.oc）の APK をダウンロードするボタン。スマホ・パソコンの両方で使う。
  import { onMount } from 'svelte';
  import { publicConfig } from '$lib/features';
  import { request, errorMessage } from '$lib/session';
  import { ApiError, json } from '$lib/api';
  import { validateDownloadURL } from '$lib/model';
  import { sizeLabel } from '$lib/format';
  import type { StoreAppBuild } from '$lib/store-app';
  import type { DownloadTicket } from '$lib/types';
  import t from '$lib/i18n/ja.json';
  export let size: 'lg' | 'md' = 'lg';
  /** 版・大きさ・SHA-256 を下に出すか（入手ページだけ出す）。 */
  export let details = true;
  export let build: StoreAppBuild | null = null;
  let error = '';
  let busy = false;
  let loading = true;

  onMount(async () => {
    try {
      build = await request<StoreAppBuild>('/v1/store-app');
    } catch (e) {
      error = e instanceof ApiError && e.status === 404 ? t['store_app.none'] : errorMessage(e);
    } finally {
      loading = false;
    }
  });

  async function download() {
    if (!build || busy) return;
    busy = true;
    error = '';
    try {
      const ticket = await request<DownloadTicket>('/v1/store-app/download', json('POST'));
      validateDownloadURL(ticket.url);
      if (import.meta.env.MODE === 'mock') {
        const { saveMockDownload } = await import('../../mocks/navigation');
        await saveMockDownload(ticket);
      } else {
        location.assign(ticket.url);
      }
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<div class="store-app-download">
  <button class={'button primary ' + size} disabled={!build || busy} on:click={download}>
    {t['store_app.download'].replace('{name}', $publicConfig.store_name)}
  </button>
  {#if loading && details}<p role="status">{t['store_app.loading']}</p>{/if}
  {#if error}<p role="alert">{error}</p>{/if}
  {#if build && details}
    <p class="store-app-version">
      {t['store_app.version']
        .replace('{version}', build.version_name)
        .replace('{size}', sizeLabel(build.size_bytes))}
    </p>
    <p class="store-hash">SHA-256: <code>{build.sha256}</code></p>
  {/if}
</div>

<style>
  .store-app-download {
    display: grid;
    justify-items: center;
    gap: 6px;
  }
  .store-app-download p {
    margin: 0;
  }
  .store-app-version {
    color: var(--c-muted);
    font-size: 13px;
  }
  .store-hash {
    font-size: 12px;
    overflow-wrap: anywhere;
    color: var(--c-muted);
  }
</style>
