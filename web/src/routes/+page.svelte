<script lang="ts">
  import AppCards from '$lib/AppCards.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>A Store</h1>
<p><a href="/apps">アプリを探す</a></p>
<h2>特集</h2>
<AppCards items={data.catalog.featured} />
<h2>新着</h2>
<AppCards items={data.catalog.new_arrivals} />
<h2>お知らせ</h2>
{#each data.notices.items as item (item.id)}
  <p><a href={'/notices/' + item.id}>{item.title}</a></p>
{/each}
<a href="/notices">すべてのお知らせ</a>
