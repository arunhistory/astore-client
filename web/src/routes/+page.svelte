<script lang="ts">
  import { onMount } from 'svelte';
  import { page } from '$app/stores';
  import Launcher from '$lib/ui/Launcher.svelte';
  import { publicConfig } from '$lib/features';
  import { request } from '$lib/session';
  import {
    visibleSections,
    announcement,
    displayConfig,
    text,
    moreHref,
    type Home,
  } from '$lib/driven';
  import AppCardV from '$lib/ui/AppCardV.svelte';
  import InfoBanner from '$lib/ui/InfoBanner.svelte';
  import type { AppSummary, Notice } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let refreshed: Home | null = null;
  $: home = refreshed ?? data.home;
  $: banner = announcement($displayConfig, location.origin);
  onMount(() => {
    const timer = setInterval(async () => {
      try {
        refreshed = await request<Home>('/v1/app/home?platform=pc');
      } catch {
        // 一時的な通信失敗では前回表示を残す。
      }
    }, 60_000);
    return () => clearInterval(timer);
  });
</script>

<h1>{text($displayConfig, 'home.title', $publicConfig.store_name)}</h1>
<p>Android と Windows のアプリを探せます。</p>
{#if $page.url.searchParams.get('signup') === 'app'}
  <p role="status">アカウントはアプリで作れます。</p>
{/if}
<div class="download-actions">
  <a class="button primary" href="/get-app">Android アプリを入手</a>
  <Launcher />
</div>
{#if banner}
  <InfoBanner kind={banner.level === 'warn' ? 'notice' : 'info'}>
    <a href={banner.url}>{banner.text}</a>
  </InfoBanner>
{/if}
{#each visibleSections(home) as section (section.id)}
  {@const href = moreHref(section.more)}
  {#if section.kind !== 'age_popular'}
    <section data-kind={section.kind}>
      {#if section.title}<h2>{section.title}</h2>{/if}
      {#if href}<a {href}>すべて見る</a>{/if}
      {#if section.kind === 'banner'}
        {#each (section.items as (AppSummary & { image_url?: string })[]).slice(0, 1) as app (app.slug)}
          <a class="driven-banner" href={'/apps/' + app.slug}>
            {#if app.image_url || app.icon_url}
              <img src={app.image_url || app.icon_url || undefined} alt={app.name} />
            {/if}
            <strong>{app.name}</strong>
            <span>{section.caption ?? ''}</span>
          </a>
        {/each}
      {:else if section.kind === 'notice'}
        {#each section.items as item ((item as Notice).id)}
          {@const notice = item as Notice}
          <InfoBanner kind="notice"><a href={'/notices/' + notice.id}>{notice.title}</a></InfoBanner
          >
        {/each}
      {:else}
        <div class="card-strip">
          {#each section.items as item ((item as AppSummary).slug)}
            <AppCardV app={item as AppSummary} />
          {/each}
        </div>
      {/if}
    </section>
  {/if}
{/each}

<style>
  .driven-banner {
    display: grid;
    gap: 12px;
    padding: 16px;
    background: var(--c-primary-soft);
    border-radius: 18px;
    color: var(--c-ink);
  }
  .driven-banner img {
    width: 100%;
    max-height: 280px;
    object-fit: contain;
  }
</style>
