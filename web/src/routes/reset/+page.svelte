<script lang="ts">
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { validPassword } from '$lib/model';
  import { request, errorMessage } from '$lib/session';
  let email = '';
  let error = '';
  let message = '';
  let busy = false;
  async function submit() {
    busy = true;
    error = '';
    try {
      
      await request('/v1/auth/password-reset/request', json('POST', {
        email
      }));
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
<form on:submit|preventDefault={submit}>
  <label>メール<input type="email" bind:value={email} required /></label>
  <button disabled={busy}>送信</button>
</form>
<a href="/login">ログイン</a>
