<script lang="ts">
  import Markdown from '$lib/Markdown.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>
<h1>FAQ・ヘルプ</h1>
<article>
  <h2>{data.result.title}</h2>
  
  <Markdown body={data.result.body_md} />
</article>
