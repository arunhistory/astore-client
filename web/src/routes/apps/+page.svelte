<script lang="ts">
  import AppCards from '$lib/AppCards.svelte';
  import { goto } from '$app/navigation';
  import type { PageData } from './$types';
  export let data: PageData;
  let q = data.query.q ?? '';
  let genre = data.query.genre ?? '';
  let os = data.query.os ?? '';
  let price = data.query.price ?? '';
  let sort = data.query.sort ?? 'new';
  function search() {
    return goto('/apps?' + new URLSearchParams({ q, genre, os, price, sort }));
  }
</script>

<h1>アプリ一覧</h1>
<form on:submit|preventDefault={search}>
  <label>キーワード<input bind:value={q} /></label>
  <label
    >ジャンル<select bind:value={genre}>
      <option value="">すべて</option>
      {#each data.genres.items as g (g.id)}<option value={g.id}>{g.name}</option>{/each}
    </select></label
  >
  <label
    >OS<select bind:value={os}>
      <option value="">すべて</option><option value="android">Android</option>
      <option value="windows">Windows</option>
    </select></label
  >
  <label
    >価格<select bind:value={price}>
      <option value="">すべて</option><option value="free">無料</option><option value="paid"
        >有料</option
      >
    </select></label
  >
  <label
    >並び順<select bind:value={sort}>
      <option value="new">新着</option><option value="popular">人気</option>
    </select></label
  >
  <button>検索</button>
</form>
<AppCards items={data.apps.items} />
{#if data.apps.next_cursor}
  <a href={'/apps?' + new URLSearchParams({ ...data.query, cursor: data.apps.next_cursor })}
    >次のページ</a
  >
{/if}
