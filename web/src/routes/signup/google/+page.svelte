<script lang="ts">
  import { publicConfig } from '$lib/features';
  import { onMount } from 'svelte';
  import { goto } from '$app/navigation';
  import { page } from '$app/stores';
  import { safeReturn } from '$lib/model';
  import { ApiError, json } from '$lib/api';
  import { navigateAuth } from '$lib/navigation';
  import { validName } from '$lib/model';
  import { request, me, errorMessage } from '$lib/session';
  import ProfileFields from '$lib/ProfileFields.svelte';
  import { emptyProfile, profileValid } from '$lib/profile';
  import Markdown from '$lib/Markdown.svelte';
  import type { LegalDoc, Me } from '$lib/types';

  type GooglePending = { email: string; name: string; expires_at: string };
  let pending: GooglePending | null = null;
  let docs: LegalDoc[] = [];
  let displayName = '';
  let consents: string[] = [];
  let marketing = false;
  let profile = emptyProfile();
  let busy = true;
  let expired = false;
  let error = '';
  $: destination = safeReturn($page.url.searchParams.get('return_to'));
  $: appDestination = destination.startsWith('/app-login?') ? destination : '/account';

  function failed(e: unknown) {
    expired = e instanceof ApiError && e.detail.code === 'signup_expired';
    error = errorMessage(e);
  }

  onMount(async () => {
    try {
      const value = await request<GooglePending>('/v1/auth/google/pending');
      docs = (await request<{ items: LegalDoc[] }>('/v1/legal/required')).items;
      displayName = value.name || value.email.split('@')[0];
      pending = value;
    } catch (e) {
      failed(e);
    } finally {
      busy = false;
    }
  });

  async function submit() {
    if (busy || !pending || expired) return;
    if (
      !profileValid(profile) ||
      !validName(displayName) ||
      !docs.every((doc) => consents.includes(doc.document_id))
    ) {
      error = '入力内容と規約への同意を確認してください';
      return;
    }
    busy = true;
    error = '';
    try {
      me.set(
        await request<Me>(
          '/v1/auth/google/complete',
          json('POST', {
            ...profile,
            display_name: displayName,
            consents,
            marketing_email: marketing,
          }),
        ),
      );
      await goto(appDestination);
    } catch (e) {
      failed(e);
    } finally {
      busy = false;
    }
  }
</script>

<section class="auth-card">
  <img src="/brand/astore-logo.svg" alt={$publicConfig.store_name} />
  <h1>Google で新規登録</h1>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if expired}
    <button
      class="google-button"
      type="button"
      on:click={() =>
        navigateAuth('/v1/auth/google/start?return_to=' + encodeURIComponent(appDestination))}
    >
      <img src="/brand/google.svg" alt="" />
      もう一度 Google でログイン
    </button>
  {:else if pending}
    <p>{pending.email}</p>
    <form on:submit|preventDefault={submit}>
      <label>表示名<input bind:value={displayName} required /></label>
      <ProfileFields bind:profile disabled={busy} />
      {#each docs as doc (doc.document_id)}
        <details>
          <summary
            >{doc.kind === 'terms' ? '利用規約' : 'プライバシーポリシー'} {doc.version}</summary
          >
          <Markdown body={doc.body_md} />
        </details>
        <label>
          <input type="checkbox" bind:group={consents} value={doc.document_id} />
          {doc.kind === 'terms' ? '利用規約' : 'プライバシーポリシー'}に同意
        </label>
      {/each}
      <label><input type="checkbox" bind:checked={marketing} />宣伝メールを受け取る</label>
      <button type="submit" disabled={busy || !profileValid(profile)}>登録する</button>
    </form>
  {:else if busy}
    <p role="status">確認中</p>
  {/if}
</section>
