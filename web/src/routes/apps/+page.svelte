<script lang="ts">
  import AppRow from '$lib/ui/AppRow.svelte';
  import AppCardV from '$lib/ui/AppCardV.svelte';
  import Chip from '$lib/ui/Chip.svelte';
  import ChipRow from '$lib/ui/ChipRow.svelte';
  import Button from '$lib/ui/Button.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
  function filter(key: string, value: string) {
    const query = new URLSearchParams(data.query);
    query.delete('cursor');
    query.delete('list');
    if (value) query.set(key, value);
    else query.delete(key);
    return '/apps?' + query;
  }
</script>

<h1>{data.query.list === 'featured' ? '特集' : 'アプリ一覧'}</h1>
<section class="filters" aria-labelledby="filters-heading">
  <h2 id="filters-heading" class="sr-only">絞り込み</h2>
  <ChipRow>
    <Chip href={filter('genre', '')} selected={!data.query.genre}>すべて</Chip>
    {#each data.genres.items as genre (genre.id)}
      <Chip href={filter('genre', genre.id)} selected={data.query.genre === genre.id}>
        {genre.name}
      </Chip>
    {/each}
  </ChipRow>
  <ChipRow>
    {#each [['', '全OS'], ['android', 'Android'], ['windows', 'Windows']] as [id, label] (id)}
      <Chip href={filter('os', id)} selected={(data.query.os ?? '') === id}>{label}</Chip>
    {/each}
  </ChipRow>
  <ChipRow>
    {#each [['', '全価格'], ['free', '無料'], ['paid', '有料']] as [id, label] (id)}
      <Chip href={filter('price', id)} selected={(data.query.price ?? '') === id}>{label}</Chip>
    {/each}
    <Chip
      href={filter('sort', 'new')}
      selected={data.query.list !== 'featured' && (data.query.sort ?? 'new') === 'new'}>新着</Chip
    >
    <Chip href={filter('sort', 'popular')} selected={data.query.sort === 'popular'}>人気</Chip>
  </ChipRow>
</section>
<p class="result-count">{data.apps.items.length}件</p>
<div class="mobile-list">
  {#each data.apps.items as app (app.slug)}
    <AppRow {app} genres={data.genres.items} />
  {:else}<p>アプリがありません</p>{/each}
</div>
<div class="desktop-grid">
  {#each data.apps.items as app (app.slug)}<AppCardV {app} />
  {:else}<p>アプリがありません</p>{/each}
</div>
{#if data.apps.next_cursor}
  <Button
    variant="soft"
    href={'/apps?' +
      new URLSearchParams({
        ...data.query,
        cursor: data.apps.next_cursor,
      })}>もっと見る</Button
  >
{/if}
