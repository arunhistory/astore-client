<script lang="ts">
  import Download from '$lib/Download.svelte';
  import { request } from '$lib/session';
  import type { LibraryItem, Platform } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let update: { source: PageData; value: LibraryItem[] } | null = null;
  $: items = update?.source === data ? update.value : data.library;
  async function reload(slug: string, platform: Platform) {
    const source = data;
    const value = (await request<{ items: LibraryItem[] }>('/v1/library')).items;
    if (source !== data) return undefined;
    update = { source, value };
    return value
      .find((item) => item.app.slug === slug)
      ?.builds.find((b) => b.platform === platform);
  }
</script>

<h1>ライブラリ</h1>
{#each items as item (item.app.slug)}
  <article>
    <h2><a href={'/apps/' + item.app.slug}>{item.app.name}</a></h2>
    <p>取得日 {item.acquired_at}</p>
    {#each item.builds as build (build.platform)}
      <p>{build.platform} {build.version_name ?? '—'}</p>
      {#if build.status === 'available'}<Download
          {build}
          reload={() => reload(item.app.slug, build.platform)}
        />
      {:else}<p>{build.status === 'halted' ? '現在配信を停止しています' : '未対応'}</p>{/if}
    {/each}
  </article>
{:else}<p>取得済みアプリがありません</p>{/each}
