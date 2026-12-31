<script lang="ts">
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import type { PageData } from './$types';
  import { page } from '$app/stores';
  import InitialPassword from '$lib/InitialPassword.svelte';
  import { request, errorMessage } from '$lib/session';
  import type { InitialIssued } from '$lib/types';
  export let data: PageData;
  let email = '';
  let name = '';
  let staff = true;
  let issued: InitialIssued | null = null;
  let issuedEmail = '';
  let error = '';
  let busy = false;
  async function create() {
    if (busy) return;
    busy = true;
    error = '';
    issued = null;
    const address = email.trim();
    try {
      issued = await request<InitialIssued>('/admin/v1/users', 'POST', {
        email: address,
        display_name: name.trim(),
        is_staff: staff,
      });
      issuedEmail = address;
      email = '';
      name = '';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>アカウント検索</h1>
<form action="/admin/users">
  <label>検索<input name="q" value={$page.url.searchParams.get('q') ?? ''} /></label>
  <button>検索</button>
</form>
<section>
  <h2>アカウントを作る</h2>
  <p>
    作ると初回パスワードが出ます。相手に渡し、最初のログインで自分のパスワードに変えてもらいます。
    メールは、相手が普段使うものでもかまいません。
  </p>
  <form on:submit|preventDefault={create}>
    <label>メール<input type="email" maxlength="254" bind:value={email} required /></label>
    <label>表示名<input maxlength="40" bind:value={name} required /></label>
    <label
      ><input
        type="checkbox"
        bind:checked={staff}
      />運営用にする（自社アプリの全機能を使える・広告なし）</label
    >
    <button disabled={busy || !email.trim() || !name.trim()}>アカウントを作る</button>
  </form>
  {#if error}<p role="alert">{error}</p>{/if}
  {#if issued}
    <InitialPassword {issued} email={issuedEmail} />
    <p><a href={'/admin/users/' + issued.user.id}>アカウント詳細を開く</a></p>
  {/if}
</section>
<div class="mobile-records">
  {#each data.result.items as row (row.id)}
    <article>
      <h2><a href={'/admin/users/' + row.id}>{row.display_name}</a></h2>
      <p>{row.email} <StatusPill status={row.status} /></p>
    </article>
  {/each}
</div>
<div class="desktop-table surface-card">
  <table>
    <thead><tr><th>表示名</th><th>メール</th><th>状態</th></tr></thead>
    <tbody>
      {#each data.result.items as row (row.id)}
        <tr
          ><td><a href={'/admin/users/' + row.id}>{row.display_name}</a></td>
          <td>{row.email}</td><td><StatusPill status={row.status} /></td></tr
        >
      {/each}
    </tbody>
  </table>
</div>
{#if data.result.next_cursor}<a
    href={'/admin/users?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}
