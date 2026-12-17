<script lang="ts">
  import '../style.css';
  import { onMount } from 'svelte';
  import { publicConfig } from '$lib/features';
  import { request } from '$lib/session';
  import { displayConfig, maintenance, type DisplayConfig } from '$lib/driven';
  onMount(() => {
    const timer = setInterval(async () => {
      try {
        displayConfig.set(await request<DisplayConfig>('/v1/app/config'));
      } catch {
        // 保存済みの表示を維持する。
      }
    }, 60_000);
    return () => clearInterval(timer);
  });
  import { beforeNavigate, goto } from '$app/navigation';
  import { mobileRedirect } from '$lib/store-app';
  import { page } from '$app/stores';
  import { notice, me } from '$lib/session';
  import TopBar from '$lib/ui/TopBar.svelte';
  import BottomNav from '$lib/ui/BottomNav.svelte';
  import SideNav from '$lib/ui/SideNav.svelte';
  import type { LayoutData } from './$types';
  export let data: LayoutData;
  beforeNavigate(({ to, cancel }) => {
    if (
      to?.url &&
      to.url.origin === location.origin &&
      mobileRedirect(to.url.pathname, data.device)
    ) {
      cancel();
      void goto('/get-app', { replaceState: true });
    }
  });
</script>

<svelte:head><title>{$publicConfig.store_name}</title></svelte:head>
{#if maintenance($displayConfig) !== null}
  <div class="info-banner notice" role="status">{maintenance($displayConfig)}</div>
{/if}
{#if data.device === 'pc'}
  <TopBar genres={data.navGenres} />
{:else}
  <header class="mobile-guide-header"><a href="/get-app">{$publicConfig.store_name}</a></header>
{/if}
<div class="shell">
  {#if data.device === 'pc'}<SideNav />{/if}
  <main>
    {#if $notice}<p role="status" class="info-banner">{$notice}</p>{/if}
    {#if $me?.profile_required && $page.url.pathname !== '/account/profile'}
      <p class="info-banner"><a href="/account/profile">プロフィールを入力してください</a></p>
    {/if}
    <slot />
  </main>
</div>
<footer>
  <a href="/help">ヘルプ</a>
  <a href="/contact">お問い合わせ</a>
  <a href="/legal/terms">利用規約</a>
  <a href="/legal/privacy">プライバシー</a>
  <a href="/legal/tokushoho">特商法表記</a>
  <a href="/legal/refund">返金規定</a>
  <a href="/legal/license">ライセンス規約</a>
  <a href="/legal/guidelines">利用ガイドライン</a>
  {#if import.meta.env.MODE === 'mock'}<small class="mock-note">確認用の模擬データです。</small
    >{/if}
</footer>
{#if data.device === 'pc'}<BottomNav />{/if}
