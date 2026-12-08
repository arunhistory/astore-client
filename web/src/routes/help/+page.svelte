<script lang="ts">
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>
<h1>FAQ・ヘルプ</h1>
<form action="/help"><label>FAQ検索<input name="q" /></label><button>検索</button></form>
{#each data.result.items as item}
  <article><h2><a href={'/help/' + item.slug}>{item.title}</a></h2>
    <Markdown body={item.body_md} /></article>
{/each}
{#if data.result.next_cursor}<a href={'/help?cursor=' + encodeURIComponent(data.result.next_cursor)}>次のページ</a>{/if}
