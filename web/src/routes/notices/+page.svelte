<script lang="ts">
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>お知らせ</h1>

{#each data.result.items as item (item.id)}
  <article>
    <h2><a href={'/notices/' + item.id}>{item.title}</a></h2>
    <Markdown body={item.body_md} />
  </article>
{/each}
{#if data.result.next_cursor}<a
    href={'/notices?cursor=' + encodeURIComponent(data.result.next_cursor)}>次のページ</a
  >{/if}
