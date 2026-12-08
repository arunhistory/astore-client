<script lang="ts">
  import { goto } from '$app/navigation';
  import { detectOS, buttonState } from '$lib/model';
  import { json } from '$lib/api';
  import { me, request, errorMessage } from '$lib/session';
  import Markdown from '$lib/Markdown.svelte';
  import Download from '$lib/Download.svelte';
  import type { AppDetail, Build, ChangelogEntry, Page, Product, Me } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  $: app = data.app;
  $: history = app.changelog;
  let cursor: string | null | undefined;
  let busy = false;
  let error = '';
  const preferred = detectOS(navigator.userAgent);
  function state(b: Build, products: Product[], user: Me | null) {
    const product =
      products.find((p) => p.platforms.includes(b.platform) && p.owned) ??
      products.find((p) => p.platforms.includes(b.platform) && p.kind === 'free') ??
      products.find((p) => p.platforms.includes(b.platform));
    return buttonState({
      loggedIn: !!user,
      owned: !!product?.owned,
      free: product?.kind === 'free',
      available: b.status === 'available',
      supported: b.status !== 'none',
    });
  }
  async function reload(platform: Build['platform']) {
    app = await request<AppDetail>('/v1/apps/' + app.slug);
    return app.builds.find((b) => b.platform === platform);
  }
  async function acquire(b: Build) {
    if (!$me) {
      await goto('/login?return_to=' + encodeURIComponent('/apps/' + app.slug));
      return;
    }
    if (busy) return;
    busy = true;
    error = '';
    try {
      const product = app.products.find(
        (p) => p.kind === 'free' && p.platforms.includes(b.platform),
      );
      if (!product) throw Error('対象の商品がありません');
      await request('/v1/acquire', json('POST', { product_id: product.id }));
      await reload(b.platform);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function more() {
    try {
      const result = await request<Page<ChangelogEntry>>(
        '/v1/apps/' + app.slug + '/changelog?' + new URLSearchParams(cursor ? { cursor } : {}),
      );
      const keys = new Set(history.map((x) => x.platform + ':' + x.version_name));
      history = [
        ...history,
        ...result.items.filter((x) => !keys.has(x.platform + ':' + x.version_name)),
      ];
      cursor = result.next_cursor;
    } catch (e) {
      error = errorMessage(e);
    }
  }
</script>

<h1>{app.name}</h1>
{#if app.icon_url}<img src={app.icon_url} alt={app.name + 'のアイコン'} />{/if}
<p>{app.summary} · {app.genre} · 年齢区分 {app.age_rating}</p>
<Markdown body={app.description_md} />
{#each app.media as media}
  {#if media.kind === 'screenshot'}
    <img src={media.url} alt={app.name + 'のスクリーンショット'} />
  {:else if /^https:\/\/www\.youtube-nocookie\.com\/embed\/[\w-]+$/.test(media.url)}
    <iframe src={media.url} title={app.name + 'の紹介動画'} allowfullscreen></iframe>
  {/if}
{/each}
{#if error}<p role="alert" class="error">{error}</p>{/if}
{#if !app.builds.some((b) => b.platform === preferred && b.status !== 'none')}
  <p>この OS には未対応</p>
{/if}
{#each [...app.builds].sort((a, b) => Number(b.platform === preferred) - Number(a.platform === preferred)) as build (build.platform)}
  <article>
    <h2>{build.platform}</h2>
    <p>バージョン {build.version_name ?? '—'} · {build.size_bytes ?? '—'} bytes</p>
    <p>動作環境 {build.min_os ?? '—'} / 更新日 {build.updated_at ?? '—'}</p>
    <p>必要な権限 {build.permissions.join('、')} / {build.channel ?? '—'}</p>
    <p>SHA-256: {build.sha256 ?? '—'}</p>
    {#if state(build, app.products, $me) === 'login' || state(build, app.products, $me) === 'acquire'}
      <button disabled={busy} on:click={() => acquire(build)}>入手する</button>
    {:else if state(build, app.products, $me) === 'download'}
      <Download {build} reload={() => reload(build.platform)} />
    {:else if state(build, app.products, $me) === 'unsupported'}
      <button disabled>この OS には未対応</button>
    {:else if state(build, app.products, $me) === 'halted'}
      <button disabled>現在配信を停止しています</button>
    {:else}
      <button disabled
        >¥{app.products.find((p) => p.platforms.includes(build.platform) && p.kind === 'paid_app')
          ?.price_jpy ?? '—'}で購入（後日対応）</button
      >
    {/if}
  </article>
{/each}
<h2>更新履歴</h2>
{#each history as entry}
  <article>
    <h3>{entry.version_name} / {entry.platform}</h3>
    <p>{entry.released_at}</p>
    <Markdown body={entry.body} />
  </article>
{/each}
{#if cursor !== null}<button on:click={more}>もっと見る</button>{/if}
{#if app.help_url}<a href={app.help_url}>アプリのヘルプ</a>{/if}
