<script lang="ts">
  import { timeLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import type { AdminTicket } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let ticket = data.result;
  let body = '';
  let replyStatus: '' | 'waiting' | 'resolved' | 'closed' = '';
  let status: 'open' | 'waiting' | 'resolved' | 'closed' = ticket.status;
  let priority = ticket.priority;
  let category = ticket.category;
  let slug = '';
  let title = '';
  let faqBody = '';
  let appId = '';
  let busy = false;
  let error = '';
  let message = '';
  const root = '/admin/v1/tickets/' + ticket.id;
  async function run(fn: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await fn();
      message = '保存しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>チケット {ticket.number}</h1>
<h2>{ticket.subject}</h2>
<p>{ticket.email} / {ticket.status}</p>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#each ticket.messages as row (row.id)}<article>
    <p>{row.author} / {timeLabel(row.created_at)}</p>
    <p>{row.body}</p>
  </article>{/each}
<form
  on:submit|preventDefault={() =>
    run(async () => {
      ticket = await request<AdminTicket>(root + '/reply', 'POST', {
        body,
        ...(replyStatus ? { status: replyStatus } : {}),
      });
      body = '';
    })}
>
  <label>返信本文<textarea bind:value={body} required></textarea></label>
  <label
    >返信後の状態<select bind:value={replyStatus}
      ><option value="">変更しない</option><option value="waiting">返信待ち</option><option
        value="resolved">解決済み</option
      ><option value="closed">終了</option></select
    ></label
  >
  <button
    disabled={busy || !body.trim() || ticket.status === 'closed' || ticket.status === 'resolved'}
    >返信</button
  >
</form>
<form
  on:submit|preventDefault={() =>
    run(async () => {
      ticket = await request<AdminTicket>(root, 'PATCH', { status, priority, category });
    })}
>
  <label
    >状態<select bind:value={status}
      >{#each ['open', 'waiting', 'resolved', 'closed'] as value (value)}
        <option {value}>{value}</option>{/each}</select
    ></label
  >
  <label
    >優先度<select bind:value={priority}
      >{#each ['low', 'normal', 'high'] as value (value)}
        <option {value}>{value}</option>{/each}</select
    ></label
  >
  <label>種別<input bind:value={category} /></label><button disabled={busy}>状態変更</button>
</form>
<form
  on:submit|preventDefault={() =>
    run(async () => {
      await request(root + '/to-faq', 'POST', {
        slug,
        title,
        body_md: faqBody,
        ...(appId ? { app_id: appId } : {}),
      });
    })}
>
  <h2>FAQ化</h2>
  <label>Slug<input bind:value={slug} required /></label>
  <label>タイトル<input bind:value={title} required /></label><label
    >本文<textarea bind:value={faqBody} required></textarea></label
  >
  <label>対象アプリID（任意）<input bind:value={appId} /></label><button disabled={busy}
    >FAQ登録</button
  >
</form>
