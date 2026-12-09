<script lang="ts">
  import { onMount } from 'svelte';
  import { session } from '../session';
  import { page } from '$app/stores';
  import Chip from './Chip.svelte';
  import ChipRow from './ChipRow.svelte';
  import StatusPill from './StatusPill.svelte';
  import { adminLinks, navActive } from './adminNav';
  export let logout: () => Promise<void>;
  let now = Date.now();
  $: fresh = !!$session.totp_fresh_until && Date.parse($session.totp_fresh_until) > now;
  onMount(() => {
    const timer = setInterval(() => (now = Date.now()), 1000);
    return () => clearInterval(timer);
  });
</script>

<header class="admin-topbar">
  <div class="admin-topbar-row">
    <a class="brand" href="/admin/">
      <img src="/admin/brand/astore-icon.svg" alt="" />管理コンソール
    </a>
    {#if $session.authenticated}
      <div class="topbar-actions">
        <StatusPill status={fresh ? 'live' : 'warn'} label={fresh ? 'TOTP 確認済み' : '要 TOTP'} />
        <button type="button" class="button outline" on:click={logout}>ログアウト</button>
      </div>
    {/if}
  </div>
</header>
{#if $session.authenticated}
  <nav class="admin-mobile-nav" aria-label="管理メニュー">
    <ChipRow>
      {#each adminLinks as link (link.href)}
        <Chip href={link.href} selected={navActive($page.url.pathname, link.href)}
          >{link.label}</Chip
        >
      {/each}
    </ChipRow>
  </nav>
{/if}
