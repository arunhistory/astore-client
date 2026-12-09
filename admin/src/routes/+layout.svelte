<script lang="ts">
  import '../style.css';
  import { session, totpRequest } from '$lib/session';
  import { api } from '$lib/api';
  import { goto } from '$app/navigation';
  import TopBar from '$lib/ui/TopBar.svelte';
  import SideNav from '$lib/ui/SideNav.svelte';
  import TotpDialog from '$lib/TotpDialog.svelte';
  let error = '';
  async function logout() {
    try {
      await api('/admin/v1/logout', 'POST');
      session.set({ authenticated: false, admin: null, totp_fresh_until: null });
      await goto('/admin/login');
    } catch (e) {
      error = e instanceof Error ? e.message : '通信エラー';
    }
  }
</script>

<TopBar {logout} />
<div class="admin-shell" class:authenticated={$session.authenticated}>
  {#if $session.authenticated}<SideNav />{/if}
  <main>
    {#if error}<p role="alert">{error}</p>{/if}
    <slot />
    {#if import.meta.env.MODE === 'mock'}
      <small class="mock-note">確認用の模擬データです。</small>
    {/if}
  </main>
</div>
{#if $totpRequest}<TotpDialog />{/if}
