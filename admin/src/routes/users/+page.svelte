<script lang="ts">
  import type { PageData } from './$types';
  import { page } from '$app/stores';
  export let data: PageData;
</script>

<h1>アカウント検索</h1>
<form action="/admin/users">
  <label>検索<input name="q" value={$page.url.searchParams.get('q') ?? ''} /></label>
  <button>検索</button>
</form>
{#each data.result.items as row (row.id)}
  <article>
    <h2><a href={'/admin/users/' + row.id}>{row.display_name}</a></h2>
    <p>{row.email} / {row.status}</p>
  </article>
{/each}
{#if data.result.next_cursor}<a
    href={'/admin/users?' +
      new URLSearchParams({
        ...Object.fromEntries($page.url.searchParams),
        cursor: data.result.next_cursor,
      })}>次のページ</a
  >{/if}
