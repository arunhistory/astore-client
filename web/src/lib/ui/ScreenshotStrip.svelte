<script lang="ts">
  import type { Media } from '../types';
  export let media: Media[];
  export let name: string;
</script>

<div class="screenshot-strip">
  {#each media as item, i (i)}
    {#if item.kind === 'screenshot'}
      <img src={item.url} alt={name + 'のスクリーンショット'} />
    {:else if /^https:\/\/www\.youtube-nocookie\.com\/embed\/[\w-]+$/.test(item.url)}
      <iframe src={item.url} title={name + 'の紹介動画'} allowfullscreen></iframe>
    {/if}
  {/each}
</div>
