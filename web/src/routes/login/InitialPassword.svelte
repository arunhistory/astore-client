<script lang="ts">
  import { ApiError, json } from '$lib/api';
  import { request, errorMessage } from '$lib/session';
  import { initialProblem, newEmail } from '$lib/initial-password';
  import t from '$lib/i18n/ja.json';
  import type { Me } from '$lib/types';
  export let challenge: string;
  export let email: string;
  export let done: (me: Me) => Promise<void>;
  export let restart: (message: string) => void;
  let password = '';
  let confirmation = '';
  let address = '';
  let error = '';
  let busy = false;
  $: problem = initialProblem(password, confirmation);
  async function submit() {
    if (busy || problem) return;
    busy = true;
    error = '';
    try {
      const result = await request<Me>(
        '/v1/auth/login/initial-password',
        json('POST', {
          challenge_id: challenge,
          new_password: password,
          new_email: newEmail(address, email),
        }),
      );
      password = '';
      confirmation = '';
      await done(result);
    } catch (e) {
      const message = errorMessage(e);
      if (
        e instanceof ApiError &&
        (e.status === 410 || e.detail.code === 'initial_password_expired')
      )
        restart(message);
      else error = message;
    } finally {
      busy = false;
    }
  }
</script>

<section class="auth-card">
  <h1>{t['initial.title']}</h1>
  <p>{t['initial.lead']}</p>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  <form on:submit|preventDefault={submit}>
    <label
      >{t['initial.new']}<input
        type="password"
        autocomplete="new-password"
        bind:value={password}
        required
      /></label
    >
    <label
      >{t['initial.confirm']}<input
        type="password"
        autocomplete="new-password"
        bind:value={confirmation}
        required
      /></label
    >
    {#if (password || confirmation) && problem}<p>{problem}</p>{/if}
    <label
      >{t['initial.email']}<input
        type="email"
        autocomplete="email"
        maxlength="254"
        bind:value={address}
      /></label
    >
    <p>{t['initial.email_note'].replace('{email}', email)}</p>
    <button type="submit" disabled={busy || !!problem}>{t['initial.submit']}</button>
    <button type="button" disabled={busy} on:click={() => restart('')}
      >{t['initial.restart']}</button
    >
  </form>
</section>
