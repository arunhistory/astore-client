<script lang="ts">
  import { goto } from '$app/navigation';
  import { page } from '$app/stores';
  import { me, request, errorMessage } from '$lib/session';
  import { json } from '$lib/api';
  import { emptyProfile, profileValid } from '$lib/profile';
  import { safeReturn } from '$lib/model';
  import ProfileFields from '$lib/ProfileFields.svelte';
  import type { Me } from '$lib/types';
  let profile = emptyProfile();
  let busy = false;
  let error = '';
  async function submit() {
    if (busy || !profileValid(profile)) return;
    busy = true;
    try {
      me.set(await request<Me>('/v1/me/profile', json('POST', profile)));
      await goto(safeReturn($page.url.searchParams.get('return_to') ?? '/account'));
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>プロフィールの入力</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if !$me}<a href="/login?return_to=/account/profile">ログインする</a>
{:else if !$me.profile_required}<p>プロフィールは入力済みです。</p>
  <a href="/account">アカウント設定</a>
{:else}
  <p>生年月日と性別を入力してください。</p>
  <form on:submit|preventDefault={submit}>
    <ProfileFields bind:profile disabled={busy} />
    <button type="submit" disabled={busy || !profileValid(profile)}>保存する</button>
  </form>
{/if}
