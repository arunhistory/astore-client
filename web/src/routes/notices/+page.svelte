<script lang="ts">
  import { dateLabel, noticeLabel } from '$lib/format';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>お知らせ</h1>

{#each data.result.items as item (item.id)}
  <article>
    <StatusPill status={item.kind} label={noticeLabel(item.kind)} />
    <small>{dateLabel(item.published_at)}</small>
    <h2><a href={'/notices/' + item.id}>{item.title}</a></h2>
    <Markdown body={item.body_md} />
  </article>
{/each}
{#if data.result.next_cursor}<a
    href={'/notices?cursor=' + encodeURIComponent(data.result.next_cursor)}>次のページ</a
  >{/if}
