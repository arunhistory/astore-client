<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import { publicConfig } from '$lib/features';
  import { goto } from '$app/navigation';
  import { navigateAuth } from '$lib/navigation';
  import { page } from '$app/stores';
  import { ApiError, json } from '$lib/api';
  import { safeReturn } from '$lib/model';
  import { request, me, errorMessage, notice } from '$lib/session';
  import { validCode, challengeMessage, profilePath } from '$lib/profile';
  import type { Me, ChallengeReply } from '$lib/types';
  let challenge = $page.url.searchParams.get('challenge_id') ?? '';
  let code = '';
  let email = '';
  let password = '';
  let busy = false;
  let error = '';
  $: returnTo = safeReturn($page.url.searchParams.get('return_to'));
  async function submit() {
    if (busy) return;
    busy = true;
    error = '';
    try {
      if (challenge && !validCode(code)) return;
      const result = challenge
        ? await request<Me>(
            '/v1/auth/login/verify',
            json('POST', { challenge_id: challenge, code }),
          )
        : await request<Me | ChallengeReply>('/v1/auth/login', json('POST', { email, password }));
      if ('challenge_id' in result) {
        challenge = result.challenge_id;
        code = '';
        return;
      }
      me.set(result);
      notice.set('');
      await goto(profilePath(result, returnTo));
    } catch (e) {
      error = challengeMessage(e, errorMessage(e));
      if (e instanceof ApiError && e.status === 410) challenge = '';
      code = '';
    } finally {
      password = '';
      busy = false;
    }
  }
</script>

<section class="auth-card">
  <img src="/brand/astore-logo.svg" alt={$publicConfig.store_name} />
  <h1>{text($displayConfig, 'login.lead', 'ログイン')}</h1>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if $page.url.searchParams.get('error') === 'email_exists'}<p role="alert">
      既存アカウントでログインしてください。
    </p>{/if}
  {#if !challenge && $publicConfig.google_login_enabled}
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
    {#if challenge}
      <p>メールに届いた確認コードを入力してください。</p>
      <label
        >確認コード<input
          inputmode="numeric"
          autocomplete="one-time-code"
          maxlength="6"
          bind:value={code}
          required
        /></label
      >
    {:else}
      <label>メール<input type="email" bind:value={email} required /></label>
      <label>パスワード<input type="password" bind:value={password} required /></label>
    {/if}
    <button type="submit" disabled={busy || (!!challenge && !validCode(code))}
      >{challenge ? '確認する' : 'ログイン'}</button
    >
    {#if challenge}<button
        type="button"
        disabled={busy}
        on:click={() => {
          challenge = '';
          code = '';
        }}>やり直す</button
      >{/if}
  </form>

  <p>
    {#if $publicConfig.signup_enabled}<a href="/signup">新規登録</a>{/if}
    {#if $publicConfig.mail_enabled}<a href="/reset">パスワード再設定</a>{/if}
  </p>
</section>
