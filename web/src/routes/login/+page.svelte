<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import { publicConfig } from '$lib/features';
  import { goto } from '$app/navigation';
  import { navigateAuth } from '$lib/navigation';
  import { page } from '$app/stores';
  import { ApiError, json } from '$lib/api';
  import { safeReturn } from '$lib/model';
  import { request, me, errorMessage, notice } from '$lib/session';
  import { challengeMessage } from '$lib/profile';
  import InitialPassword from './InitialPassword.svelte';
  import { factorDigits } from '$lib/platform';
  import type { Me, ChallengeReply } from '$lib/types';
  import { assert, passkeySupported, type PasskeyOptions } from '$lib/passkey';
  let challenge = $page.url.searchParams.get('challenge_id') ?? '';
  let code = '';
  let method: 'email' | 'totp' | undefined;
  $: digits = factorDigits(code, method !== 'email');
  let email = '';
  let password = '';
  let initial = '';
  let busy = false;
  let error = '';
  $: returnTo = safeReturn($page.url.searchParams.get('return_to'));
  const canPasskey = passkeySupported();
  // パスキーのログインは新しい端末のコードと二段階認証を省く（22 §5A）。
  async function passkey() {
    if (busy) return;
    busy = true;
    error = '';
    try {
      const options = await request<PasskeyOptions>('/v1/auth/passkey/start', json('POST', {}));
      const credential = await assert(options);
      if (!credential) return;
      const result = await request<Me>(
        '/v1/auth/passkey/finish',
        json('POST', { challenge_id: options.challenge_id, credential }),
      );
      me.set(result);
      notice.set('');
      await goto(returnTo);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function signedIn(result: Me) {
    me.set(result);
    notice.set('');
    await goto(returnTo);
  }
  async function submit() {
    if (busy) return;
    busy = true;
    error = '';
    try {
      if (challenge && !digits) return;
      const result = challenge
        ? await request<Me>(
            '/v1/auth/login/verify',
            json('POST', { challenge_id: challenge, code: digits }),
          )
        : await request<Me | ChallengeReply>('/v1/auth/login', json('POST', { email, password }));
      if ('challenge_id' in result && result.purpose === 'initial_password') {
        initial = result.challenge_id;
        return;
      }
      if ('challenge_id' in result) {
        challenge = result.challenge_id;
        method = result.purpose === 'totp' ? 'totp' : (result.method ?? 'email');
        code = '';
        return;
      }
      await signedIn(result);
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

{#if initial}
  <InitialPassword
    challenge={initial}
    {email}
    done={signedIn}
    restart={(message) => {
      initial = '';
      error = message;
    }}
  />
{:else}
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
    {#if !challenge && canPasskey}
      <button class="button outline" type="button" disabled={busy} on:click={passkey}
        >パスキーでログイン</button
      >
    {/if}
    <form on:submit|preventDefault={submit}>
      {#if challenge}
        {#if method === 'email'}
          <p>メールに届いた6桁の確認コードを入力してください。</p>
        {:else if method === 'totp'}
          <p>認証アプリの6桁か、予備コードの8桁を入力してください。</p>
        {:else}
          <p>メールまたは認証アプリの6桁、もしくは予備コードの8桁を入力してください。</p>
        {/if}
        <label
          >確認コード<input
            inputmode="numeric"
            autocomplete="one-time-code"
            maxlength={method === 'email' ? 6 : 9}
            bind:value={code}
            required
          /></label
        >
      {:else}
        <label>メール<input type="email" bind:value={email} required /></label>
        <label>パスワード<input type="password" bind:value={password} required /></label>
      {/if}
      <button type="submit" disabled={busy || (!!challenge && !digits)}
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
      アカウントはアプリで作れます。<a href="/get-app">アプリを入手</a>
      {#if $publicConfig.mail_enabled}<a href="/reset">パスワード再設定</a>{/if}
    </p>
  </section>
{/if}
