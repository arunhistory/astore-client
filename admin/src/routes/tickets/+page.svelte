<script lang="ts">
  import SupportSettings from '$lib/SupportSettings.svelte';
  import type { PageData } from './$types';
  import { page } from '$app/stores';
  export let data: PageData;
</script>

<h1>問い合わせ</h1>
<form action="/admin/tickets">
  <label>状態<input name="status" value={$page.url.searchParams.get('status') ?? ''} /></label>
  <label>種別<input name="category" value={$page.url.searchParams.get('category') ?? ''} /></label>
  <label>優先度<input name="priority" value={$page.url.searchParams.get('priority') ?? ''} /></label
  >
  <label>検索<input name="q" value={$page.url.searchParams.get('q') ?? ''} /></label>
  <button>検索</button>
</form>
{#each data.result.items as row (row.id)}
  <article>
    <h2><a href={'/admin/tickets/' + row.id}>{row.subject}</a></h2>
    <p>{row.email} / {row.status}</p>
  </article>
{/each}
{#if data.result.next_cursor}<a
    href={'/admin/tickets?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}

<SupportSettings />
