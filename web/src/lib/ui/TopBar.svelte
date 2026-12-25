<script lang="ts">
  import { page } from '$app/stores';
  import { me, notice, request, errorMessage } from '../session';
  import { json } from '../api';
  let leaving = false;
  async function logout() {
    if (leaving) return;
    leaving = true;
    try {
      await request('/v1/auth/logout', json('POST'));
      me.set(null);
      notice.set('');
      location.replace('/');
    } catch (e) {
      notice.set(errorMessage(e));
    } finally {
      leaving = false;
    }
  }
  import Icon from './Icon.svelte';
  import StoreBrand from './StoreBrand.svelte';
  import SearchField from './SearchField.svelte';
  import ChipRow from './ChipRow.svelte';
  import Chip from './Chip.svelte';
  export let genres: { id: string; name: string }[] = [];
  function genreHref(id: string, params: URLSearchParams) {
    const query = new URLSearchParams(params);
    query.delete('cursor');
    query.delete('list');
    if (id) query.set('genre', id);
    else query.delete('genre');
    return '/apps?' + query;
  }
</script>

<header class="topbar">
  <div class="topbar-row">
    <StoreBrand />
    <div class="topbar-search"><SearchField value={$page.url.searchParams.get('q') ?? ''} /></div>
    <div class="topbar-actions">
      <a href="/get-app">Android アプリ</a>
      <a class="icon-link" href="/notices" aria-label="お知らせ"><Icon name="bell" /></a>
      {#if $me}
        <a class="account-avatar" href="/me/lists" aria-label="ほしいものと事前登録">
          {Array.from($me.display_name)[0] ?? 'A'}
        </a>
        <button type="button" class="button outline sm" disabled={leaving} on:click={logout}
          >ログアウト</button
        >
      {:else}
        <a class="button outline sm" href="/login">ログイン</a>
      {/if}
    </div>
  </div>
  <div class="topbar-chips">
    <ChipRow>
      <Chip
        href={genreHref('', $page.url.searchParams)}
        selected={!$page.url.searchParams.get('genre')}>すべて</Chip
      >
      {#each genres as genre (genre.id)}
        <Chip
          href={genreHref(genre.id, $page.url.searchParams)}
          selected={$page.url.searchParams.get('genre') === genre.id}>{genre.name}</Chip
        >
      {/each}
    </ChipRow>
  </div>
</header>
