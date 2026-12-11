<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { validPassword } from '$lib/model';
  import { request, errorMessage } from '$lib/session';
  let password = '';
  let error = '';
  let message = '';
  let busy = false;
  async function submit() {
    if (!$publicConfig.mail_enabled) return;
    busy = true;
    error = '';
    try {
      if (!validPassword(password)) throw Error('パスワードは10〜128文字です');
      await request(
        '/v1/auth/password-reset/confirm',
        json('POST', {
          token: $page.url.searchParams.get('token'),
          password,
        }),
      );
      message = '再設定しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      password = '';
      busy = false;
    }
  }
</script>

<h1>パスワード再設定</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if $publicConfig.mail_enabled}
  <form on:submit|preventDefault={submit}>
    <label>新しいパスワード<input type="password" bind:value={password} required /></label>
    <button disabled={busy}>送信</button>
  </form>
{:else}<p role="status">{mailUnavailable}</p>{/if}
<a href="/login">ログイン</a>
