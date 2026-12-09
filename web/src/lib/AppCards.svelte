<script lang="ts">
  import type { AppSummary } from './types';
  export let items: AppSummary[] = [];
</script>

<div class="cards">
  {#each items as app (app.slug)}
    <article>
      {#if app.icon_url}<img src={app.icon_url} alt={app.name + 'のアイコン'} />{/if}
      <h2><a href={'/apps/' + app.slug}>{app.name}</a></h2>
      <p>{app.summary}</p>
      <p>{app.genre} · {app.platforms.join(' / ')} · {app.is_free ? '無料' : '配信情報'}</p>
    </article>
  {:else}
    <p>アプリがありません</p>
  {/each}
</div>
