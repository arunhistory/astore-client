<script lang="ts">
  import Icon from './Icon.svelte';
  import { page } from '$app/stores';
  export let value = '';
</script>
<form class="search-field" action="/apps">
  {#if $page.url.pathname === '/apps'}
    {#each ['genre', 'os', 'price', 'sort'] as key (key)}
      {#if $page.url.searchParams.has(key)}
        <input type="hidden" name={key} value={$page.url.searchParams.get(key) ?? ''} />
      {/if}
    {/each}
  {/if}
  <button type="submit" aria-label="検索"><Icon name="search" /></button>
  <input name="q" aria-label="アプリやゲームを検索" placeholder="アプリやゲームを検索"
    {value} />
</form>

