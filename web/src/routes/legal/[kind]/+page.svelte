<script lang="ts">
  import { dateLabel, legalLabel } from '$lib/format';
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>

<h1>規約</h1>
<article>
  <h2>{legalLabel(data.result.kind)}</h2>
  <p>版 {data.result.version} / {dateLabel(data.result.published_at)}</p>
  <Markdown body={data.result.body_md} />
</article>
