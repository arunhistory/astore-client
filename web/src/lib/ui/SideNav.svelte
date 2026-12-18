<script lang="ts">
  import { page } from '$app/stores';
  import Icon from './Icon.svelte';
  const links = [
    { href: '/', label: 'ホーム', icon: 'home' },
    { href: '/apps', label: 'カテゴリ', icon: 'search' },
    { href: '/me/lists', label: 'ほしいもの・事前登録', icon: 'library' },
    { href: '/notices', label: 'お知らせ', icon: 'bell' },
    { href: '/help', label: 'ヘルプ', icon: 'info' },
    { href: '/ranking', label: 'ランキング', icon: 'apps' },
  ];
</script>

<nav class="side-nav" aria-label="サイドナビゲーション">
  {#each links as link (link.href)}
    {@const active =
      link.href === '/' ? $page.url.pathname === '/' : $page.url.pathname.startsWith(link.href)}
    <a href={link.href} aria-current={active ? 'page' : undefined} class:active>
      <Icon name={link.icon} />{link.label}
    </a>
  {/each}
</nav>
