<script lang="ts">
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { request, errorMessage } from '$lib/session';
  import words from '$lib/i18n/ja.json';
  import {
    assert,
    launcherReturn,
    launcherUrl,
    passkeySupported,
    type PasskeyOptions,
  } from '$lib/passkey';
  // W21（22 §5A.2）：ランチャーのためにブラウザでパスキーを使い、1 回限りのコードを 127.0.0.1 に返す。
  const target = launcherReturn($page.url.searchParams);
  let busy = false;
  let error = '';
  let done = false;
  async function start() {
    if (!target || busy) return;
    busy = true;
    error = '';
    try {
      const options = await request<PasskeyOptions>(
        '/v1/app/auth/passkey/start',
        json('POST', { ticket: target.ticket }),
      );
      const credential = await assert(options);
      if (!credential) {
        error = words['passkey.cancelled'];
        return;
      }
      const result = await request<{ code: string }>(
        '/v1/app/auth/passkey/finish',
        json('POST', { challenge_id: options.challenge_id, credential }),
      );
      done = true;
      location.assign(launcherUrl(target.port, result.code));
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<svelte:head><meta name="referrer" content="no-referrer" /></svelte:head>
<section class="auth-card">
  <h1>{words['passkey.title']}</h1>
  {#if !target}
    <p role="alert">{words['passkey.bad_link']}</p>
  {:else if target.flow === 'register'}
    <p role="status">{words['passkey.register_in_app']}</p>
  {:else if !passkeySupported()}
    <p role="alert">{words['passkey.unsupported']}</p>
  {:else if done}
    <p role="status">{words['passkey.returning']}</p>
  {:else}
    <p>{words['passkey.lead']}</p>
    {#if error}<p role="alert" class="error">{error}</p>{/if}
    <button class="button primary" type="button" disabled={busy} on:click={start}
      >{words['passkey.use']}</button
    >
  {/if}
</section>
