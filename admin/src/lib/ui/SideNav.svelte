<script lang="ts">
  import { page } from '$app/stores';
  import Icon from './Icon.svelte';
  import { adminLinks, navActive } from './adminNav';
</script>

<nav class="side-nav" aria-label="サイドナビゲーション">
  {#each adminLinks as link (link.href)}
    {@const active = navActive($page.url.pathname, link.href)}
    <a href={link.href} class:active aria-current={active ? 'page' : undefined}>
      <Icon name={link.icon} />{link.label}
    </a>
  {/each}
</nav>
