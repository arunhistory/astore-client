<script lang="ts">
  import { onMount } from 'svelte';
  import { request, me, errorMessage } from '$lib/session';
  import { dateLabel } from '$lib/format';
  import { json } from '$lib/api';
  import t from '$lib/i18n/ja.json';
  import type { Page } from '$lib/types';
  export let slug: string;
  type Review = {
    id: string;
    rating: number;
    body: string;
    version_name: string | null;
    author_name: string;
    created_at: string;
    edited: boolean;
    helpful_count: number;
    reply: { body: string; created_at: string } | null;
    mine?: boolean;
    voted?: boolean;
  };
  type Summary = { average: number | null; count: number; histogram: number[] };
  type ReviewPage = Page<Review> & { summary: Summary };
  const sorts = ['helpful', 'new', 'rating_desc', 'rating_asc'];
  const reasons = ['offensive', 'personal_info', 'spam', 'unrelated', 'other'];
  const stars = [5, 4, 3, 2, 1];
  const word = (key: string) => t[('review.' + key) as keyof typeof t];
  const shown = new Map<string, number>();
  const controller = new AbortController();
  const { signal } = controller;
  let busy = false;
  let error = '';
  let notice = '';
  let compact = true;
  let filter = '';
  let sort = 'helpful';
  let summary: Summary | undefined;
  let items: Review[] = [];
  let next: string | null = null;
  let editor: HTMLDetailsElement;
  let rating = 0;
  let body = '';
  let reporting = '';
  let elapsed = 0;
  let reason = '';
  let detail = '';
  $: path = '/v1/apps/' + encodeURIComponent(slug) + '/reviews';

  function track(node: HTMLElement, id: string) {
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting && !shown.has(id)) shown.set(id, performance.now());
    });
    observer.observe(node);
    return {
      destroy() {
        observer.disconnect();
        shown.delete(id);
      },
    };
  }

  async function load(append = false) {
    if (busy || signal.aborted) return;
    busy = true;
    error = '';
    const params = new URLSearchParams({ limit: '20', sort: compact ? 'new' : sort });
    if (filter) params.set('stars', filter);
    if (append && next) params.set('cursor', next);
    try {
      const page = await request<ReviewPage>(path + '?' + params, { signal });
      summary = page.summary;
      const unique = new Map((append ? items : []).map((r) => [r.id, r] as const));
      for (const item of page.items) unique.set(item.id, item);
      items = [...unique.values()];
      next = page.next_cursor;
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }

  function expand() {
    compact = false;
    reporting = '';
    items = [];
    next = null;
    void load();
  }

  async function write(url: string, method: string, data?: unknown) {
    if (busy || !$me || signal.aborted) return;
    if (method === 'DELETE' && url === path + '/mine' && !confirm(word('confirm'))) return;
    busy = true;
    error = '';
    notice = '';
    try {
      const result = await request<{ status: string } | undefined>(url, {
        ...json(method, data),
        signal,
      });
      if (url === path + '/mine') {
        body = '';
        rating = 0;
        const saved = result?.status === 'published' ? 'saved' : 'held';
        notice = word(method === 'DELETE' ? 'deleted' : saved);
      }
      if (method === 'POST') {
        notice = word('reported');
        reporting = '';
        detail = '';
        reason = '';
      }
    } catch (e) {
      error = errorMessage(e);
      return;
    } finally {
      busy = false;
    }
    await load();
  }

  function report(id: string) {
    const now = performance.now();
    elapsed = Math.round(Math.min(2147483647, Math.max(0, now - (shown.get(id) ?? now))));
    reporting = id;
    reason = '';
    detail = '';
  }

  onMount(() => {
    void load();
    return () => controller.abort();
  });
</script>

<section>
  <h2>{word('title')}</h2>
  {#if summary}
    <p>
      {summary.count < 3 || summary.average === null
        ? word('few')
        : '★ ' + summary.average.toFixed(1)}
      ({summary.count}
      {word('count')})
    </p>
    <p>
      {#each stars as n (n)}<span>★{n} ({summary.histogram[n - 1]}) </span>{/each}
    </p>
  {/if}
  {#if error}
    <p role="alert">{error}</p>
    <button disabled={busy} on:click={() => load()}>{t.refresh}</button>
  {/if}
  {#if notice}<p role="status">{notice}</p>{/if}
  {#if $me}
    <details bind:this={editor}>
      <summary>{word('edit')}</summary>
      <p>{word('note')}</p>
      <form on:submit|preventDefault={() => write(path + '/mine', 'PUT', { rating, body })}>
        <label
          >{word('filter')}
          <select disabled={busy} bind:value={rating}>
            <option value={0} disabled>—</option>
            {#each stars as n (n)}<option value={n}>★{n}</option>{/each}
          </select>
        </label>
        <label>{word('body')}<textarea disabled={busy} bind:value={body}></textarea></label>
        <button disabled={busy || !rating || Array.from(body).length > 1000}>{word('save')}</button>
        <button type="button" disabled={busy} on:click={() => write(path + '/mine', 'DELETE')}>
          {word('remove')}
        </button>
      </form>
    </details>
  {/if}
  {#if !compact}
    <form on:submit|preventDefault={expand}>
      <label
        >{word('sort')}
        <select disabled={busy} bind:value={sort}>
          {#each sorts as key (key)}<option value={key}>{word(key)}</option>{/each}
        </select>
      </label>
      <label
        >{word('filter')}
        <select disabled={busy} bind:value={filter}>
          <option value="">{t.all}</option>
          {#each stars as n (n)}<option value={String(n)}>★{n}</option>{/each}
        </select>
      </label>
      <button disabled={busy}>{t.refresh}</button>
    </form>
  {/if}
  {#each compact ? items.slice(0, 5) : items as item (item.id)}
    {@const url = '/v1/reviews/' + encodeURIComponent(item.id)}
    <article use:track={item.id}>
      <h3>★{item.rating} · {item.author_name}</h3>
      <small
        >{dateLabel(item.created_at)}
        {item.version_name ?? ''}
        {item.edited ? word('edited') : ''}</small
      >
      <p class="body">{item.body}</p>
      {#if item.reply}
        <blockquote>
          <strong>{word('reply')} · {dateLabel(item.reply.created_at)}</strong>
          <p class="body">{item.reply.body}</p>
        </blockquote>
      {/if}
      {#if $me && item.mine}
        <button
          disabled={busy}
          on:click={() => {
            rating = item.rating;
            body = item.body;
            editor.open = true;
            editor.scrollIntoView();
          }}>{word('edit')}</button
        >
      {:else if $me}
        <button
          disabled={busy}
          on:click={() => write(url + '/helpful', item.voted ? 'DELETE' : 'PUT')}
        >
          {word(item.voted ? 'undo' : 'help')} ({item.helpful_count})
        </button>
        <button disabled={busy} on:click={() => report(item.id)}>{word('report')}</button>
        {#if reporting === item.id}
          <form
            on:submit|preventDefault={() =>
              write(url + '/report', 'POST', { reason, detail, viewed_ms: elapsed })}
          >
            <label
              >{word('reason')}
              <select required bind:value={reason}>
                <option disabled value="">—</option>
                {#each reasons as key (key)}<option value={key}>{word(key)}</option>{/each}
              </select>
            </label>
            <label>{word('detail')}<textarea bind:value={detail}></textarea></label>
            <button disabled={busy || !reason || Array.from(detail).length > 200}
              >{word('submit')}</button
            >
            <button type="button" disabled={busy} on:click={() => (reporting = '')}
              >{t.cancel}</button
            >
          </form>
        {/if}
      {:else}
        <p>{word('help')} ({item.helpful_count})</p>
      {/if}
    </article>
  {/each}
  {#if busy}<p role="status">{t.load}</p>{/if}
  {#if compact && summary && summary.count > 0}
    <button disabled={busy} on:click={expand}>{word('more')}</button>
  {:else if !compact && next}
    <button disabled={busy} on:click={() => load(true)}>{word('more')}</button>
  {/if}
</section>

<style>
  .body {
    overflow-wrap: anywhere;
    white-space: pre-wrap;
  }
  article {
    padding-block: 1rem;
    border-block-start: 1px solid currentColor;
  }
  textarea {
    display: block;
    width: 100%;
    min-height: 6rem;
  }
</style>
