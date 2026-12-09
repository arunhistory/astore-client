<script lang="ts">
  import AppIcon from '$lib/ui/AppIcon.svelte';
  import StatsRow from '$lib/ui/StatsRow.svelte';
  import OsBadge from '$lib/ui/OsBadge.svelte';
  import ScreenshotStrip from '$lib/ui/ScreenshotStrip.svelte';
  import StatusPill from '$lib/ui/StatusPill.svelte';
  import Icon from '$lib/ui/Icon.svelte';
  import { ageLabel, sizeLabel, osLabel, dateLabel, priceLabel } from '$lib/format';
  import { goto } from '$app/navigation';
  import { detectOS, buttonState } from '$lib/model';
  import { json } from '$lib/api';
  import { me, request, errorMessage } from '$lib/session';
  import Markdown from '$lib/Markdown.svelte';
  import Download from '$lib/Download.svelte';
  import type { AppDetail, Build, ChangelogEntry, Page, Product, Me } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let detailOverride: { source: AppDetail; value: AppDetail } | null = null;
  let historyOverride: {
    source: AppDetail;
    items: ChangelogEntry[];
    cursor: string | null;
  } | null = null;
  $: app = detailOverride?.source === data.app ? detailOverride.value : data.app;
  $: history = historyOverride?.source === data.app ? historyOverride.items : app.changelog;
  $: cursor = historyOverride?.source === data.app ? historyOverride.cursor : undefined;
  $: genreName = data.genres.find((genre) => genre.id === app.genre)?.name ?? '不明なジャンル';
  $: builds = [...app.builds].sort(
    (a, b) =>
      Number(b.status === 'available') - Number(a.status === 'available') ||
      Number(b.platform === preferred) - Number(a.platform === preferred),
  );
  $: primary = builds.find((build) => build.status === 'available') ?? builds[0];
  let loadingHistory = false;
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
    const source = data.app;
    const value = await request<AppDetail>('/v1/apps/' + app.slug);
    if (source !== data.app) return undefined;
    detailOverride = { source, value };
    return value.builds.find((b) => b.platform === platform);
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
    if (loadingHistory) return;
    loadingHistory = true;
    const source = data.app;
    try {
      const result = await request<Page<ChangelogEntry>>(
        '/v1/apps/' + app.slug + '/changelog?' + new URLSearchParams(cursor ? { cursor } : {}),
      );
      if (source !== data.app) return;
      const keys = new Set(history.map((x) => x.platform + ':' + x.version_name));
      const items = [
        ...history,
        ...result.items.filter((x) => !keys.has(x.platform + ':' + x.version_name)),
      ];
      historyOverride = { source, items, cursor: result.next_cursor };
    } catch (e) {
      error = errorMessage(e);
    } finally {
      loadingHistory = false;
    }
  }

  async function share() {
    try {
      if (navigator.share) await navigator.share({ title: app.name, url: location.href });
      else await navigator.clipboard.writeText(location.href);
    } catch (e) {
      if (!(e instanceof DOMException && e.name === 'AbortError')) error = errorMessage(e);
    }
  }
</script>

<div class="detail-page">
  <div class="section-heading">
    <a class="icon-link" href="/apps" aria-label="戻る"><Icon name="back" /></a>
    <button class="button soft" type="button" on:click={share} aria-label="共有">
      <Icon name="share" />
    </button>
  </div>
  <div class="detail-title">
    <AppIcon {app} size={84} />
    <div>
      <h1>{app.name}</h1>
      <p>ある〜ん · {genreName}</p>
      <p>{app.summary}</p>
    </div>
  </div>
  <StatsRow
    items={[
      { label: 'サイズ', value: sizeLabel(primary?.size_bytes) },
      { label: '年齢区分', value: ageLabel(app.age_rating) },
      { label: 'バージョン', value: primary?.version_name ?? '—' },
    ]}
  />
  {#if error}<p role="alert" class="error">{error}</p>{/if}
  {#if !app.builds.some((b) => b.platform === preferred && b.status === 'available')}
    <p>この端末（{osLabel(preferred)}）向けの版はありません</p>
  {/if}
  <div class="download-actions">
    {#each builds as build (build.platform)}
      {@const button = state(build, app.products, $me)}
      <div>
        <OsBadge platform={build.platform} />
        {#if button === 'login' || button === 'acquire'}
          <button
            class={build.platform === primary?.platform ? 'button primary lg' : 'button outline'}
            disabled={busy}
            on:click={() => acquire(build)}>入手する</button
          >
        {:else if button === 'download'}
          <Download
            {build}
            secondary={build.platform !== primary?.platform}
            reload={() => reload(build.platform)}
          />
        {:else if button === 'unsupported'}
          <button disabled>この OS には未対応</button>
        {:else if button === 'halted'}
          <button disabled>現在配信を停止しています</button>
        {:else}
          <button disabled
            >{priceLabel(
              app.products.find(
                (p) => p.platforms.includes(build.platform) && p.kind === 'paid_app',
              )?.price_jpy ?? null,
            )}
            で購入（後日対応）</button
          >
        {/if}
      </div>
    {/each}
  </div>
  <ScreenshotStrip media={app.media} name={app.name} />
  <h2>このアプリについて</h2>
  <Markdown body={app.description_md} />
  <h2>新機能</h2>
  {#each history as entry (entry.platform + ':' + entry.version_name)}
    <article>
      <h3>{entry.version_name} / {osLabel(entry.platform)}</h3>
      <p>{dateLabel(entry.released_at)}</p>
      <Markdown body={entry.body} />
    </article>
  {/each}
  {#if cursor !== null}<button class="button soft" disabled={loadingHistory} on:click={more}
      >もっと見る</button
    >{/if}
  <h2>OS 別の情報</h2>
  {#each builds as build (build.platform)}
    <details>
      <summary
        ><OsBadge platform={build.platform} />
        <StatusPill
          status={build.status}
          label={build.status === 'available'
            ? '入手可'
            : build.status === 'halted'
              ? '配信停止'
              : '未対応'}
        />
        {build.min_os ?? '—'} · {sizeLabel(build.size_bytes)} · {dateLabel(build.updated_at)}
      </summary>
      <p>必要な権限 {build.permissions.join('、') || 'なし'}</p>
      <p>配信区分：{build.channel ?? '—'}</p>
      <p>SHA-256: <code>{build.sha256 ?? '—'}</code></p>
    </details>
  {/each}
  <h2>サポート</h2>
  {#if app.help_url}<p><a href={app.help_url}>アプリのヘルプ</a></p>{/if}
  <p><a href="/contact">不具合報告</a></p>
  <p><a href="/legal/license">ライセンス規約</a></p>
</div>
