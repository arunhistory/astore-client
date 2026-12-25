<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import { publicConfig } from '$lib/features';
  import { browserDevice } from '$lib/store-app';
  import StoreQR from '$lib/ui/StoreQR.svelte';
  import StoreAppDownload from '$lib/ui/StoreAppDownload.svelte';
  import { page } from '$app/stores';
  import Launcher from '$lib/ui/Launcher.svelte';
  import { openProduct } from '$lib/platform';
  const device = browserDevice(navigator.userAgent);
  $: product = openProduct($page.url.searchParams.get('app') ?? '');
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
    {#if device === 'android' && product}
      <a class="button primary" href={product.intent} rel="external">アプリで開く</a>
    {/if}
    <StoreAppDownload />
    {#if device !== 'android'}
      <p class="pc-hint">
        ダウンロードした APK を Android 端末に移して入れてください。スマホで QR
        コードを読むと、端末から直接ダウンロードできます。
      </p>
      <StoreQR bare />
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
  .pc-hint {
    color: var(--c-muted);
    font-size: 13px;
  }
</style>
