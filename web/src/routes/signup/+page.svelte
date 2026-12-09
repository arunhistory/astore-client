<script lang="ts">
  import { json } from '$lib/api';
  import { navigateAuth } from '$lib/navigation';
  import { validEmail, validName, validPassword } from '$lib/model';
  import { request, me, errorMessage } from '$lib/session';
  import Markdown from '$lib/Markdown.svelte';
  import type { Me } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let email = '';
  let password = '';
  let displayName = '';
  let marketing = false;
  let consents: string[] = [];
  let error = '';
  let done = false;
  let busy = false;
  async function submit() {
    if (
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
  <img src="/brand/astore-logo.svg" alt="A Store" />
  <h1>新規登録</h1>
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if done}
    <p role="status">確認メールを送信しました。メールのリンクから確認してください。</p>
    <a href="/account">アカウントへ</a>
  {:else}
    <button
      class="google-button"
      type="button"
      on:click={() => navigateAuth('/v1/auth/google/start?return_to=/')}
    >
      <img
        src="https://developers.google.com/static/identity/images/g-logo.png"
        alt=""
        referrerpolicy="no-referrer"
      />
      Google でログイン
    </button>
    <p>または</p>
    <form on:submit|preventDefault={submit}>
      <label>メール<input type="email" bind:value={email} required /></label>
      <label>表示名<input bind:value={displayName} required /></label>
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
      <button type="submit" disabled={busy}>登録する</button>
    </form>
  {/if}
</section>
