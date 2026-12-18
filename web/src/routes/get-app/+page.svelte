<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import { publicConfig } from '$lib/features';
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { ApiError, json } from '$lib/api';
  import { validateDownloadURL } from '$lib/model';
  import { browserDevice, type StoreAppBuild } from '$lib/store-app';
  import { sizeLabel } from '$lib/format';
  import StoreQR from '$lib/ui/StoreQR.svelte';
  import type { DownloadTicket } from '$lib/types';

  import { page } from '$app/stores';
  import Launcher from '$lib/ui/Launcher.svelte';
  import { openProduct } from '$lib/platform';
  const device = browserDevice(navigator.userAgent);
  $: product = openProduct($page.url.searchParams.get('app') ?? '');
  let build: StoreAppBuild | null = null;
  let error = '';
  let busy = false;
  let loading = device !== 'iphone';

  onMount(async () => {
    if (device === 'iphone') return;
    try {
      build = await request<StoreAppBuild>('/v1/store-app');
    } catch (e) {
      error =
        e instanceof ApiError && e.status === 404
          ? '現在配信中の版はありません。'
          : errorMessage(e);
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

<section class="auth-card store-guide">
  <img src="/brand/astore-logo.svg" alt={$publicConfig.store_name} />
  <h1>
    {device === 'iphone'
      ? $publicConfig.store_name
      : text($displayConfig, 'get_app.headline', $publicConfig.store_name + ' アプリ')}
  </h1>
  {#if device === 'iphone'}
    <p>iPhone には対応していません。パソコンからご利用ください</p>
  {:else}
    {#if $displayConfig.texts['get_app.lead']}<p>{$displayConfig.texts['get_app.lead']}</p>{/if}
    {#if error}<p role="alert">{error}</p>{/if}
    {#if loading}<p role="status">配信情報を確認中</p>{/if}
    {#if build}<p>バージョン {build.version_name} / {sizeLabel(build.size_bytes)}</p>{/if}
    {#if device === 'android'}
      {#if product}
        <a class="button primary" href={product.intent} rel="external">アプリで開く</a>
      {/if}
      <button class="button primary lg" disabled={!build || busy} on:click={download}>
        {$publicConfig.store_name} アプリをダウンロード
      </button>
      {#if build}<p class="store-hash">SHA-256: <code>{build.sha256}</code></p>{/if}
    {:else}
      <StoreQR />
      <Launcher />
    {/if}
    <h2>入れ方</h2>
    <ol>
      <li>Android 端末で APK をダウンロードします。</li>
      <li>必要に応じて「この提供元のアプリを許可」を有効にします。</li>
      <li>インストールを実行し、完了後は許可を解除します。</li>
    </ol>
    {#if device === 'pc'}<a href="/">PC 版ストアへ</a>{/if}
  {/if}
</section>

<style>
  .store-guide ol {
    text-align: left;
  }
  .store-hash {
    font-size: 12px;
    overflow-wrap: anywhere;
  }
</style>
