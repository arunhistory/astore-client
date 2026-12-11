<script lang="ts">
  import { displayConfig, text } from '$lib/driven';
  import AppIcon from '$lib/ui/AppIcon.svelte';
  import Tabs from '$lib/ui/Tabs.svelte';
  import InfoBanner from '$lib/ui/InfoBanner.svelte';
  import OsBadge from '$lib/ui/OsBadge.svelte';
  import { downloadFile } from '$lib/build';
  import { detectOS } from '$lib/model';
  import { dateLabel, osLabel } from '$lib/format';
  import Download from '$lib/Download.svelte';
  import StoreQR from '$lib/ui/StoreQR.svelte';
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

  let tab = 'owned';
  const preferred = detectOS(navigator.userAgent);
  const tabs = [
    { id: 'owned', label: '入手済み' },
    { id: 'updates', label: 'アップデート' },
  ];
  function sortedBuilds(builds: LibraryItem['builds']) {
    return builds
      .filter((b) => b.platform === 'android' || b.platform === 'windows')
      .sort(
        (a, b) =>
          Number(!!downloadFile(b)) - Number(!!downloadFile(a)) ||
          Number(b.platform === preferred) - Number(a.platform === preferred),
      );
  }
</script>

<h1>ライブラリ</h1>
<Tabs items={tabs} selected={tab} change={(id) => (tab = id)} />
{#if tab === 'updates'}
  <InfoBanner title="アップデート">配信中の最新版を各アプリから取得できます。</InfoBanner>
{/if}
<p>{items.length}件 · この端末：{osLabel(preferred)}</p>
{#each items as item (item.app.slug)}
  <article>
    <div class="library-title">
      <AppIcon app={item.app} size={56} />
      <div>
        <h2><a href={'/apps/' + item.app.slug}>{item.app.name}</a></h2>
        <small>取得日 {dateLabel(item.acquired_at)}</small>
      </div>
    </div>
    {#each sortedBuilds(item.builds) as build, i (build.platform)}
      <p><OsBadge platform={build.platform} /> {build.version_name ?? '—'}</p>
      {#if build.platform === 'android' && downloadFile(build)}
        <StoreQR />
      {:else if build.platform === 'windows' && downloadFile(build) && item.products.some( (product) => product.platforms.includes(build.platform), )}
        <Download
          {build}
          secondary={i !== 0}
          reload={() => reload(item.app.slug, build.platform)}
        />
      {:else}<p>{build.status === 'halted' ? '現在配信を停止しています' : '未対応'}</p>{/if}
    {/each}
  </article>
{:else}<p>{text($displayConfig, 'library.empty', '取得済みアプリがありません')}</p>{/each}
<InfoBanner title="インストール手順">
  ダウンロードしたファイルは、各OSのインストール手順を確認してから実行してください。
</InfoBanner>
