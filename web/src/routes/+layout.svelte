<script lang="ts">
  import '../style.css';
  import { notice } from '$lib/session';
  import TopBar from '$lib/ui/TopBar.svelte';
  import BottomNav from '$lib/ui/BottomNav.svelte';
  import SideNav from '$lib/ui/SideNav.svelte';
  import type { LayoutData } from './$types';
  export let data: LayoutData;
</script>

<TopBar genres={data.navGenres} />
<div class="shell">
  <SideNav />
  <main>
    {#if $notice}<p role="status" class="info-banner">{$notice}</p>{/if}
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
  {#if import.meta.env.MODE === 'mock'}<small class="mock-note">確認用の模擬データです。</small
    >{/if}
</footer>
<BottomNav />
