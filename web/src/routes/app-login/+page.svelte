<script lang="ts">
  import { publicConfig } from '$lib/features';
  import { me, request, errorMessage } from '$lib/session';
  import { json } from '$lib/api';
  import { handoffURL } from '$lib/store-app';
  import type { PageData } from './$types';

  export let data: PageData;
  let busy = false;
  let error = '';

  async function handoff() {
    if (busy || !data.state || !data.challenge || !$me) return;
    busy = true;
    error = '';
    try {
      const value = await request<{ redirect: string }>(
        '/v1/app/handoff',
        json('POST', { state: data.state, challenge: data.challenge }),
      );
      location.assign(handoffURL(value.redirect, data.state));
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function cancel() {
    if (data.state) location.assign('astore://login?error=cancelled&state=' + data.state);
  }
</script>

<svelte:head><meta name="referrer" content="no-referrer" /></svelte:head>
<section class="auth-card">
  <img src="/brand/astore-logo.svg" alt={$publicConfig.store_name} />
  <h1>{$publicConfig.store_name} アプリへログイン</h1>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if data.state && data.challenge && $me}
    <p>{$publicConfig.store_name} アプリにこのアカウント（{$me.email}）でログインしますか？</p>
    <button disabled={busy} on:click={handoff}>ログイン</button>
    <button class="button outline" disabled={busy} on:click={cancel}>やめる</button>
  {:else}
    <p role="alert">ログインリンクが無効です。アプリからやり直してください。</p>
  {/if}
</section>
