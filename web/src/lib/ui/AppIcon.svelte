<script lang="ts">
  import { iconColor } from '../format';
  export let app: { slug: string; name: string; icon_url: string | null };
  export let size = 56;
  let failedUrl = '';
</script>

<span
  class="app-icon"
  style:--icon-size={size + 'px'}
  style:--icon-color={'var(' + iconColor(app.slug) + ')'}
  class:gold={iconColor(app.slug) === '--c-fallback-1'}
>
  {#if app.icon_url && app.icon_url !== failedUrl}
    <img
      src={app.icon_url}
      alt={app.name + 'のアイコン'}
      on:error={() => (failedUrl = app.icon_url ?? '')}
    />
  {:else}
    <span aria-hidden="true">{Array.from(app.name)[0] ?? 'A'}</span>
  {/if}
</span>

<style>
  .app-icon {
    display: inline-grid;
    place-items: center;
    width: var(--icon-size);
    height: var(--icon-size);
    flex: 0 0 var(--icon-size);
    border-radius: 25%;
    background: var(--icon-color);
    color: #fff;
    font: 800 calc(var(--icon-size) * 0.36) var(--font-heading);
    overflow: hidden;
  }
  .gold {
    color: #15172b;
  }
  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
</style>
