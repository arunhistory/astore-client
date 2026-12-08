<script lang="ts">
  import { page } from '$app/stores';
  import { json } from '$lib/api';
  import { request, me, errorMessage } from '$lib/session';
  import type { Faq, TicketCategory } from '$lib/types';
  let category: TicketCategory = 'other';
  let email = '';
  let subject = '';
  let body = '';
  let appSlug = $page.url.searchParams.get('app') ?? '';
  let suggestions: Pick<Faq, 'slug' | 'title'>[] | null = null;
  let result: { number: number; status: 'open' | 'waiting'; auto_reply: string | null } | null =
    null;
  let error = '';
  let busy = false;
  let resolved = false;
  async function run(action: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      await action();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function suggest() {
    if (!subject.trim() || !body.trim() || [...body].length > 4000)
      throw Error('件名と本文を確認してください');
    suggestions = (
      await request<{ items: Pick<Faq, 'slug' | 'title'>[] }>(
        '/v1/support/suggest',
        json('POST', {
          subject,
          body,
          ...(appSlug ? { app_slug: appSlug } : {}),
        }),
      )
    ).items;
  }
  async function send() {
    result = await request(
      '/v1/support/tickets',
      json('POST', {
        category,
        subject,
        body,
        ...(appSlug ? { app_slug: appSlug } : {}),
        ...(!$me ? { email } : {}),
      }),
    );
  }
</script>

<h1>お問い合わせ</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#if result}
  <p role="status">チケット番号：{result.number}</p>
  {#if result.auto_reply}<p>{result.auto_reply}</p>{/if}
  {#if $me}<a href={'/contact/ticket/' + result.number}>チケットを確認</a>{/if}
{:else if resolved}<p role="status">解決済み。問い合わせは送信していません。</p>
{:else if suggestions}
  <h2>FAQ候補</h2>
  {#each suggestions as faq (faq.slug)}<p>
      <a href={'/help/' + faq.slug} target="_blank" rel="noreferrer">{faq.title}</a>
    </p>{/each}
  <p>解決しましたか？</p>
  <button on:click={() => (resolved = true)}>はい</button>
  <button disabled={busy} on:click={() => run(send)}>いいえ・問い合わせを送信</button>
  <button on:click={() => (suggestions = null)}>入力に戻る</button>
{:else}
  <form on:submit|preventDefault={() => run(suggest)}>
    <label
      >種別<select bind:value={category}>
        <option value="other">その他</option><option value="bug">不具合報告</option>
        <option value="request">機能要望</option><option value="report">通報</option>
        <option value="account">アカウント</option>
      </select></label
    >
    {#if !$me}<label>メール<input type="email" bind:value={email} required /></label>{/if}
    <label>対象アプリ（任意）<input bind:value={appSlug} /></label>
    <label>件名<input bind:value={subject} required /></label>
    <label>本文<textarea bind:value={body} maxlength="4000" required></textarea></label>
    <button disabled={busy}>FAQ候補を確認</button>
  </form>
{/if}
