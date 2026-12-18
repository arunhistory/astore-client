<script lang="ts">
  import AppIcon from './AppIcon.svelte';
  import { genreLabel, osLabel } from '../format';
  import type { AppSummary } from '../types';
  export let app: AppSummary;
  export let genres: { id: string; name: string }[];
  export let rank: number | undefined = undefined;
  export let owned = false;
</script>

<article class="app-row">
  {#if rank}<strong class="rank">{rank}</strong>{/if}
  <a class="app-row-main" href={'/apps/' + app.slug}>
    <AppIcon {app} />
    <span
      ><strong>{app.name}</strong><small
        >{genreLabel(app.genre, genres)}
        · {app.platforms.map(osLabel).join(' / ')}</small
      ></span
    >
  </a>
  <a class="button outline sm" href={'/apps/' + app.slug}>
    {owned ? '入手済み・詳細を見る' : '詳細を見る'}
  </a>
</article>
