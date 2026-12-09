<script lang="ts">
  import FeatureHero from '$lib/ui/FeatureHero.svelte';
  import AppCardV from '$lib/ui/AppCardV.svelte';
  import AppRow from '$lib/ui/AppRow.svelte';
  import SectionHeader from '$lib/ui/SectionHeader.svelte';
  import InfoBanner from '$lib/ui/InfoBanner.svelte';
  import type { PageData } from './$types';
  export let data: PageData;
</script>
{#if data.catalog.featured[0]}
  <FeatureHero app={data.catalog.featured[0]} genres={data.navGenres} />
{:else}<h1>A Store</h1>{/if}
<SectionHeader title="ある〜んのおすすめ" href="/apps" />
<div class="card-strip">
  {#each data.catalog.featured.slice(1) as app (app.slug)}
    <AppCardV {app} />
  {:else}<p>おすすめはありません。</p>{/each}
</div>
<SectionHeader title="新着" href="/apps?sort=new" />
<div class="card-strip">
  {#each data.catalog.new_arrivals as app (app.slug)}<AppCardV {app} />{/each}
</div>
<SectionHeader title="人気ランキング" href="/apps?sort=popular" />
<section>
  {#each data.popular.items.slice(0, 5) as app, index (app.slug)}
    <AppRow {app} genres={data.navGenres} rank={index + 1} owned={data.owned.includes(app.slug)} />
  {/each}
</section>
{#if data.notices.items[0]}
  <InfoBanner kind="notice" title="お知らせ">
    <a href={'/notices/' + data.notices.items[0].id}>{data.notices.items[0].title}</a>
  </InfoBanner>
{/if}

