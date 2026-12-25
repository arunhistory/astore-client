<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import type { AppSummary } from '$lib/types';
  import AppRow from '$lib/ui/AppRow.svelte';
  import t from '$lib/i18n/ja.json';
  import type { PageData } from './$types';
  export let data: PageData;
  const kinds = [
    'acquisitions_7d',
    'acquisitions_30d',
    'downloads_7d',
    'downloads_30d',
    'rating',
    'new',
  ] as const;
  const label = (key: string) => t[('rank.' + key) as keyof typeof t];
  let kind: (typeof kinds)[number] = kinds[0];
  let os = '';
  let genre = '';
  let error = '';
  let loading = true;
  let items: { rank: number; app: AppSummary }[] = [];
  let current: AbortController | undefined;

  async function refresh() {
    current?.abort();
    const controller = new AbortController();
    current = controller;
    const query = new URLSearchParams({ kind });
    if (os) query.set('os', os);
    if (genre) query.set('genre', genre);
    error = '';
    loading = true;
    items = [];
    try {
      const result = await request<{ items: typeof items }>('/v1/ranking?' + query, {
        signal: controller.signal,
      });
      if (!controller.signal.aborted) items = result.items;
    } catch (e) {
      if (!controller.signal.aborted) error = errorMessage(e);
    } finally {
      if (!controller.signal.aborted) loading = false;
    }
  }
  onMount(() => {
    void refresh();
    return () => current?.abort();
  });
</script>

<h1>{t['rank.title']}</h1>
<form class="inline-filters" on:submit|preventDefault={refresh}>
  <label
    >{t['rank.kind']}
    <select bind:value={kind}>
      {#each kinds as key (key)}<option value={key}>{label(key)}</option>{/each}
    </select>
  </label>
  <label
    >{t['rank.genre']}
    <select bind:value={genre}>
      <option value="">{t.all}</option>
      {#each data.navGenres as g (g.id)}<option value={g.id}>{g.name}</option>{/each}
    </select>
  </label>
  <label
    >{t['rank.os']}
    <select bind:value={os}>
      <option value="">{t.all}</option>
      <option value="android">Android</option>
      <option value="windows">Windows</option>
    </select>
  </label>
  <button class="button primary" type="submit">{t.refresh}</button>
</form>
{#if loading}<p role="status">{t.load}</p>
{:else if error}<p role="alert">{error}</p>
{:else}
  {#each items as item (item.app.slug)}
    <AppRow rank={item.rank} app={item.app} genres={data.navGenres} />
  {:else}
    <p>{t['rank.empty']}</p>
  {/each}
{/if}
