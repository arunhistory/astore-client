<script lang="ts">
  import { publicConfig, mailUnavailable } from '$lib/features';
  import { json } from '$lib/api';
  import { request, errorMessage } from '$lib/session';
  let email = '';
  let error = '';
  let message = '';
  let busy = false;
  async function submit() {
    if (!$publicConfig.mail_enabled) return;
    busy = true;
    error = '';
    try {
      await request(
        '/v1/auth/password-reset/request',
        json('POST', {
          email,
        }),
      );
      message = '再設定の案内を送信しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>パスワード再設定</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if $publicConfig.mail_enabled}
  <form on:submit|preventDefault={submit}>
    <label>メール<input type="email" bind:value={email} required /></label>
    <button disabled={busy}>送信</button>
  </form>
{:else}<p role="status">{mailUnavailable}</p>{/if}
<a href="/login">ログイン</a>
