<script lang="ts">
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import type { PageData } from './$types';
  import { page } from '$app/stores';
  import InitialPassword from '$lib/InitialPassword.svelte';
  import { request, errorMessage } from '$lib/session';
  import type { InitialIssued } from '$lib/types';
  export let data: PageData;
  let mailbox = '';
  let name = '';
  let issued: InitialIssued | null = null;
  let issuedEmail = '';
  let error = '';
  let busy = false;
  async function create() {
    if (busy) return;
    busy = true;
    error = '';
    issued = null;
    const box = mailbox.trim().toLowerCase();
    try {
      issued = await request<InitialIssued>('/admin/v1/users', 'POST', {
        mailbox: box,
        display_name: name.trim(),
      });
      issuedEmail = box + '@' + data.domain;
      mailbox = '';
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
  <h2>運営用アカウントを作る</h2>
  <p>
    運営の人だけが使うアカウントです。自社アプリの全機能を使えて、広告が出ません。
    レビューは書けません。初回パスワードを相手に渡し、最初のログインで自分のパスワードに変えてもらいます。
  </p>
  {#if data.domain}
    <form on:submit|preventDefault={create}>
      <label
        >メールの @ の前<input
          maxlength="64"
          autocapitalize="none"
          autocomplete="off"
          spellcheck="false"
          bind:value={mailbox}
          required
        /></label
      >
      <p>アドレス：{mailbox.trim().toLowerCase() || '…'}@{data.domain}</p>
      <label>表示名<input maxlength="40" bind:value={name} required /></label>
      <button disabled={busy || !mailbox.trim() || !name.trim()}>運営用アカウントを作る</button>
    </form>
  {:else}<p role="alert">運営のドメインが設定されていないので、作れません。</p>{/if}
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
