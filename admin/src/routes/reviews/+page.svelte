<script lang="ts">
  import { goto, invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { segment } from '$lib/api';
  import {
    reviewTabs,
    hideReasons,
    findingLabels,
    canHide,
    type AdminReview,
    type ReviewTab,
  } from '$lib/wp30';
  import type { PageData } from './$types';
  export let data: PageData;
  let busy = '';
  let error = '';
  let message = '';
  let hiding: AdminReview | null = null;
  let reason = '';
  let note = '';
  let replying: AdminReview | null = null;
  let reply = '';

  function tabLink(tab: ReviewTab) {
    const q = new URLSearchParams({ tab });
    if (data.appId) q.set('app_id', data.appId);
    return '/admin/reviews?' + q.toString();
  }
  async function act(review: AdminReview, path: string, method = 'POST', body?: unknown) {
    busy = review.id;
    error = '';
    message = '';
    try {
      await request('/admin/v1/reviews/' + segment(review.id) + path, method, body);
      message = '保存しました';
      hiding = null;
      replying = null;
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = '';
    }
  }
  function openHide(review: AdminReview) {
    hiding = review;
    reason = '';
    note = '';
  }
  function openReply(review: AdminReview) {
    replying = review;
    reply = review.reply ?? '';
  }
</script>

<h1>レビュー</h1>
<nav class="tabs" aria-label="レビューの絞り込み">
  {#each reviewTabs as tab (tab.id)}
    <a href={tabLink(tab.id)} aria-current={data.tab === tab.id ? 'page' : undefined}>{tab.label}</a
    >
  {/each}
  <a href="/admin/ng-words">NG ワード</a>
</nav>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
{#if data.result.items.length === 0}<p>該当するレビューはありません。</p>{/if}
{#each data.result.items as review (review.id)}
  <article class="card" data-review={review.id}>
    <header>
      <strong>{review.app_name}</strong>
      <span aria-label="星">{'★'.repeat(review.rating)}{'☆'.repeat(5 - review.rating)}</span>
      <span>段階 {review.risk_level}・点数 {review.risk_score.toFixed(1)}</span>
      <span
        >{review.status === 'held'
          ? '非公開'
          : review.status === 'hidden'
            ? '非表示'
            : '公開中'}</span
      >
    </header>
    <p class="body">{review.body}</p>
    <p class="meta">
      <a href={'/admin/users/' + review.user_id}>{review.author_name}</a>
      ・{review.version_name ?? '版なし'}・{new Date(review.created_at).toLocaleString('ja-JP')}
      ・役に立った {review.helpful_count}
    </p>
    {#if review.findings.length}
      <p>自動チェック：{review.findings.map((f) => findingLabels[f] ?? f).join('、')}</p>
    {/if}
    {#if review.reports?.length}
      <p>通報：{review.reports.map((r) => r.reason + ' ' + r.count + ' 件').join('、')}</p>
    {/if}
    {#if review.held_reason}<p>保留の理由：{review.held_reason}</p>{/if}
    {#if review.reply}<p class="reply">運営の返信：{review.reply}</p>{/if}
    <div class="actions">
      {#if review.status === 'held'}
        <button disabled={busy === review.id} on:click={() => act(review, '/publish')}
          >公開する</button
        >
      {/if}
      {#if review.status !== 'hidden'}
        <button disabled={busy === review.id} on:click={() => openHide(review)}>非表示にする</button
        >
      {:else}
        <button disabled={busy === review.id} on:click={() => act(review, '/restore')}>戻す</button>
      {/if}
      <button disabled={busy === review.id} on:click={() => openReply(review)}>
        {review.reply ? '返信を直す' : '返信する'}
      </button>
      {#if review.reply}
        <button disabled={busy === review.id} on:click={() => act(review, '/reply', 'DELETE')}
          >返信を消す</button
        >
      {/if}
    </div>
    {#if hiding?.id === review.id}
      <form
        class="sub"
        on:submit|preventDefault={() => act(review, '/hide', 'POST', { reason, note })}
      >
        <label
          >理由（必須）
          <select bind:value={reason} name="reason">
            <option value="">選んでください</option>
            {#each hideReasons as r (r.id)}<option value={r.id}>{r.label}</option>{/each}
          </select>
        </label>
        <label
          >メモ{reason === 'other' ? '（必須）' : ''}<textarea bind:value={note} maxlength="500"
          ></textarea></label
        >
        <p>非表示にすると本人の受信箱に知らせが届きます。TOTP の確認があります。</p>
        <button disabled={busy === review.id || !canHide(reason, note)}>非表示にする</button>
        <button type="button" on:click={() => (hiding = null)}>やめる</button>
      </form>
    {/if}
    {#if replying?.id === review.id}
      <form
        class="sub"
        on:submit|preventDefault={() => act(review, '/reply', 'PUT', { body: reply })}
      >
        <label>返信（1〜1000 文字）<textarea bind:value={reply} maxlength="1000"></textarea></label>
        <button disabled={busy === review.id || reply.trim() === ''}>返信を保存</button>
        <button type="button" on:click={() => (replying = null)}>やめる</button>
      </form>
    {/if}
  </article>
{/each}
{#if data.result.next_cursor}
  <button
    on:click={() => {
      const q = new URLSearchParams({ tab: data.tab, cursor: data.result.next_cursor ?? '' });
      if (data.appId) q.set('app_id', data.appId);
      goto('/admin/reviews?' + q.toString());
    }}>次へ</button
  >
{/if}

<style>
  .tabs {
    display: flex;
    gap: 12px;
    margin: 12px 0;
  }
  .tabs a[aria-current='page'] {
    font-weight: bold;
    text-decoration: underline;
  }
  article header {
    display: flex;
    flex-wrap: wrap;
    gap: 12px;
  }
  .body {
    white-space: pre-wrap;
  }
  .meta {
    color: var(--c-muted, #666);
  }
  .actions {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }
  .sub label {
    display: block;
    margin: 8px 0;
  }
  textarea {
    display: block;
    width: 100%;
    min-height: 64px;
  }
</style>
