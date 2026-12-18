<script lang="ts">
  import { page } from '$app/stores';
  import Icon from './Icon.svelte';
  const links = [
    { href: '/', label: 'ホーム', icon: 'home' },
    { href: '/apps', label: 'さがす', icon: 'search' },
    { href: '/me/lists', label: 'ほしいもの・事前登録', icon: 'library' },
    { href: '/ranking', label: 'ランキング', icon: 'apps' },
  ];
</script>

<nav class="bottom-nav" aria-label="下部ナビゲーション">
  {#each links as link (link.href)}
    {@const active =
      link.href === '/' ? $page.url.pathname === '/' : $page.url.pathname.startsWith(link.href)}
    <a href={link.href} aria-current={active ? 'page' : undefined} class:active>
      <span><Icon name={link.icon} /></span>{link.label}
    </a>
  {/each}
</nav>
