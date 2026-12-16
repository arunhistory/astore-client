<script lang="ts">
  import { publicConfig, signupClosed, mailUnavailable } from '$lib/features';
  import { json } from '$lib/api';
  import { navigateAuth } from '$lib/navigation';
  import { validEmail, validName, validPassword } from '$lib/model';
  import { request, me, errorMessage } from '$lib/session';
  import ProfileFields from '$lib/ProfileFields.svelte';
  import { emptyProfile, profileValid } from '$lib/profile';
  import Markdown from '$lib/Markdown.svelte';
  import type { Me } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let email = '';
  let password = '';
  let displayName = '';
  let marketing = false;
  let profile = emptyProfile();
  let consents: string[] = [];
  let error = '';
  let done = false;
  let busy = false;
  async function submit() {
    if (!$publicConfig.signup_enabled) return;
    if (
      !profileValid(profile) ||
      !validEmail(email) ||
      !validName(displayName) ||
      !validPassword(password) ||
      !data.docs.every((d) => consents.includes(d.document_id))
    ) {
      error = '入力内容と規約への同意を確認してください';
      return;
    }
    busy = true;
    error = '';
    try {
      me.set(
        await request<Me>(
          '/v1/auth/signup',
          json('POST', {
            ...profile,
            email,
            password,
            display_name: displayName,
            consents,
            marketing_email: marketing,
          }),
        ),
      );
      done = true;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
      password = '';
    }
  }
</script>

<section class="auth-card">
  <img src="/brand/astore-logo.svg" alt={$publicConfig.store_name} />
  <h1>新規登録</h1>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if !$publicConfig.signup_enabled}
    <p role="status">{signupClosed}</p>
    <a href="/login">ログインへ</a>
  {:else if done}
    {#if $publicConfig.mail_enabled}
      <p role="status">確認メールを送信しました。メールのリンクから確認してください。</p>
    {:else}<p role="status">{mailUnavailable}</p>{/if}
    <a href="/account">アカウントへ</a>
  {:else}
    {#if $publicConfig.google_login_enabled}
      <button
        class="google-button"
        type="button"
        on:click={() => navigateAuth('/v1/auth/google/start?return_to=/')}
      >
        <img src="/brand/google.svg" alt="" />
        Google でログイン
      </button>
      <p>または</p>
    {/if}
    <form on:submit|preventDefault={submit}>
      <label>メール<input type="email" bind:value={email} required /></label>
      <label>表示名<input bind:value={displayName} required /></label>
      <ProfileFields bind:profile disabled={busy} />
      <label>パスワード<input type="password" bind:value={password} required /></label>
      {#each data.docs as doc (doc.document_id)}
        <details>
          <summary
            >{doc.kind === 'terms' ? '利用規約' : 'プライバシーポリシー'} {doc.version}</summary
          >
          <Markdown body={doc.body_md} />
        </details>
        <label
          ><input type="checkbox" bind:group={consents} value={doc.document_id} />
          {doc.kind === 'terms' ? '利用規約' : 'プライバシーポリシー'}に同意</label
        >
      {/each}
      <label><input type="checkbox" bind:checked={marketing} />宣伝メールを受け取る</label>
      <button type="submit" disabled={busy || !profileValid(profile)}>登録する</button>
    </form>
  {/if}
</section>
