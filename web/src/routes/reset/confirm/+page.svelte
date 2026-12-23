<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { validPassword } from '$lib/model';
  import { request, errorMessage } from '$lib/session';
  import { resetFactor } from '$lib/platform';
  let password = '';
  let factor = '';
  $: extra = resetFactor(factor);
  let error = '';
  let message = '';
  let busy = false;
  async function submit() {
    if (busy || !extra || message || !$publicConfig.mail_enabled) return;
    busy = true;
    error = '';
    try {
      if (!validPassword(password)) throw Error('パスワードは10〜128文字です');
      await request(
        '/v1/auth/password-reset/confirm',
        json('POST', {
          token: $page.url.searchParams.get('token'),
          password,
          ...extra,
        }),
      );
      message = '再設定しました。アプリ・ランチャーでは新しいパスワードでログインしてください';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      password = '';
      factor = '';
      busy = false;
    }
  }
</script>

<svelte:head><meta name="referrer" content="no-referrer" /></svelte:head>
<h1>パスワード再設定</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if $publicConfig.mail_enabled}
  <form on:submit|preventDefault={submit}>
    <label>新しいパスワード<input type="password" bind:value={password} required /></label>
    <label>
      二段階認証を利用している場合は、認証アプリの6桁か予備コードの8桁を入力
      <input
        type="text"
        inputmode="numeric"
        autocomplete="one-time-code"
        maxlength="9"
        bind:value={factor}
      />
    </label>
    <button disabled={busy || !extra || !!message}>送信</button>
  </form>
{:else}<p role="status">{mailUnavailable}</p>{/if}
{#if message}
  <p>
    PenACE.oc アプリ・ランチャーを開き、新しいパスワードでログインしてください。
    <a href="/get-app">アプリを入手</a>
  </p>
{/if}
<a href="/login">Web でログイン</a>
