<script lang="ts">
  import AppIcon from './AppIcon.svelte';
  import { genreLabel, osLabel } from '../format';
  import type { AppSummary } from '../types';
  export let app: AppSummary;
  export let genres: { id: string; name: string }[];
</script>

<article class="feature-hero">
  <div class="feature-art">
    <div class="feature-circle"></div>
    <div class="feature-towers"><i></i><i></i><i></i></div>
    <small>今日の特集</small>
    <h1>{app.summary}</h1>
  </div>
  <div class="feature-meta">
    <AppIcon {app} size={72} />
    <div>
      <h2><a href={'/apps/' + app.slug}>{app.name}</a></h2>
      <p>{genreLabel(app.genre, genres)} · {app.platforms.map(osLabel).join(' / ')}</p>
    </div>
    <a href={'/apps/' + app.slug} class="button primary lg">入手</a>
  </div>
</article>
