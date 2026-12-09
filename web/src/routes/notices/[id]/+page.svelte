<script lang="ts">
  import { dateLabel, noticeLabel } from '$lib/format';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>お知らせ</h1>
<article>
    <StatusPill status={data.result.kind} label={noticeLabel(data.result.kind)} />
    <small>{dateLabel(data.result.published_at)}</small>
  <h2>{data.result.title}</h2>

  <Markdown body={data.result.body_md} />
</article>
