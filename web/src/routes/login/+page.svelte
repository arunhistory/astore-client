<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import { publicConfig } from '$lib/features';
  import { goto } from '$app/navigation';
  import { navigateAuth } from '$lib/navigation';
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { safeReturn } from '$lib/model';
  import { request, me, errorMessage, notice } from '$lib/session';
  import type { Me } from '$lib/types';
  let email = '';
  let password = '';
  let busy = false;
  let error = '';
  $: returnTo = safeReturn($page.url.searchParams.get('return_to'));
  async function submit() {
    busy = true;
    error = '';
    try {
      me.set(await request<Me>('/v1/auth/login', json('POST', { email, password })));
      notice.set('');
      await goto(returnTo);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      password = '';
      busy = false;
    }
  }
</script>

<section class="auth-card">
  <img src="/brand/astore-logo.svg" alt="A Store" />
  <h1>{text($displayConfig, 'login.lead', 'ログイン')}</h1>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if $page.url.searchParams.get('error') === 'email_exists'}<p role="alert">
      既存アカウントでログインしてください。
    </p>{/if}
  {#if $publicConfig.google_login_enabled}
    <button
      class="google-button"
      type="button"
      on:click={() =>
        navigateAuth('/v1/auth/google/start?return_to=' + encodeURIComponent(returnTo))}
    >
      <img src="/brand/google.svg" alt="" />
      Google でログイン
    </button>
    <p>または</p>
  {/if}
  <form on:submit|preventDefault={submit}>
    <label>メール<input type="email" bind:value={email} required /></label>
    <label>パスワード<input type="password" bind:value={password} required /></label>
    <button type="submit" disabled={busy}>ログイン</button>
  </form>

  <p>
    {#if $publicConfig.signup_enabled}<a href="/signup">新規登録</a>{/if}
    {#if $publicConfig.mail_enabled}<a href="/reset">パスワード再設定</a>{/if}
  </p>
</section>
