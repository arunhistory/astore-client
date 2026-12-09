<script lang="ts">
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import type { PageData } from './$types';
  import { page } from '$app/stores';
  export let data: PageData;
</script>

<h1>アカウント検索</h1>
<form action="/admin/users">
  <label>検索<input name="q" value={$page.url.searchParams.get('q') ?? ''} /></label>
  <button>検索</button>
</form>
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
