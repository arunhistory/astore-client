<script lang="ts">
  import '../style.css';
  import { session, totpRequest } from '$lib/session';
  import { api } from '$lib/api';
  import { goto } from '$app/navigation';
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

<header>
  <strong>A Store 管理コンソール</strong>
  {#if $session.authenticated}
    <nav aria-label="管理メニュー">
      <a href="/admin/">ダッシュボード</a><a href="/admin/apps">アプリ</a>
      <a href="/admin/users">アカウント</a><a href="/admin/tickets">問い合わせ</a>
      <a href="/admin/notices">お知らせ</a><a href="/admin/security">セキュリティ</a>
      <a href="/admin/audit">監査</a><a href="/admin/server">サーバー状態</a>
      <a href="/admin/legal">規約</a>
    </nav>
    <button on:click={logout}>ログアウト</button>
  {/if}
</header>
<main>
  {#if error}<p role="alert">{error}</p>{/if}<slot />
</main>
{#if $totpRequest}<TotpDialog />{/if}
