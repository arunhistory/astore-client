<script lang="ts">
  import { goto } from '$app/navigation';
  import { api } from '$lib/api';
  import { validTotp } from '$lib/model';
  import { session, errorMessage } from '$lib/session';
  import type { AdminSession } from '$lib/types';
  let email = '';
  let password = '';
  let totp = '';
  let busy = false;
  let error = '';
  async function submit() {
    if (!validTotp(totp) || busy) return;
    busy = true;
    error = '';
    try {
      session.set(await api<AdminSession>('/admin/v1/login', 'POST', { email, password, totp }));
      await goto('/admin/');
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
      password = '';
      totp = '';
    }
  }
</script>

<h1>管理者ログイン</h1>
{#if error}<p role="alert">{error}</p>{/if}
<form on:submit|preventDefault={submit}>
  <label>メール<input type="email" bind:value={email} required /></label>
  <label>パスワード<input type="password" bind:value={password} required /></label>
  <label
    >TOTP<input
      bind:value={totp}
      maxlength="6"
      inputmode="numeric"
      autocomplete="one-time-code"
    /></label
  >
  <button disabled={busy || !validTotp(totp)}>ログイン</button>
</form>
